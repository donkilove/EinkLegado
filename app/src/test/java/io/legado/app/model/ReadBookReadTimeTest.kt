package io.legado.app.model

import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.room.Room
import io.legado.app.constant.AppConst
import io.legado.app.data.AppDatabase
import io.legado.app.data.DbProvider
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.ReadRecord
import io.legado.app.help.config.AppConfig
import io.legado.app.testing.TestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx
import java.util.concurrent.TimeUnit

/**
 * `ReadBook.resetData()` 的阅读时长口径：基数只取**本机**那一行（AC-1 / AC-2）。
 *
 * 背景（既有缺陷，见 docs/specs/done/readrecord-time-inflation.md）：
 * `ReadRecord` 主键是 `(deviceId, bookName)`，每台设备记自己那一行，展示时求和。
 * 但 `resetData()` 曾用 `getReadTime(bookName)`（= 跨设备求和）作本机行基数，
 * `upReadTime()` 再累加本次阅读并 REPLACE 写回本机行，形成自激放大：
 * 打开书 ← 全设备之和；同步传对端；对端打开 ← 两边之和……每轮近似翻倍。
 * 真机实测总时长被放大到 1234 天（单本「绍宋」1197 天）。
 *
 * **为什么断言「resetData + upReadTime 之后的库值」而不是「resetData 之后」**：
 * `resetData()` 只写内存字段 `readRecord`，真正落库发生在 `upReadTime()`。
 * 若只断言 `resetData` 之后的库内容，看到的永远是插入时的原值，
 * 无论基数取错与否都会通过——那是假 Green（本次实现中已实际踩到）。
 *
 * 口径的纯函数判定另见 `ReadRecordMergeBaseTimeTest`（无需 Robolectric）。
 *
 * 环境陷阱，都已绕开：
 * - `AppConst` 的 `<clinit>` 读应用签名（`packageInfo.signatures!!`），
 *   Robolectric 默认不提供，须先给本包补一个，否则静态初始化直接 NPE。
 * - `AppConst.androidId` 在 Robolectric 下取不到真实 ANDROID_ID，回退为字符串
 *   `"null"`。测试一律用 `AppConst.androidId` 本身，不硬编码设备标识。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class ReadBookReadTimeTest {

    private lateinit var db: AppDatabase
    private val myDevice get() = AppConst.androidId

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

        // AppConst 静态初始化需要本包签名，Robolectric 默认不给
        val info = PackageInfo().apply {
            packageName = context.packageName
            signatures = arrayOf(Signature("00"))
        }
        shadowOf(context.packageManager).installPackage(info)

        AppDatabase.dbCallback.skipSeedData = true
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.dbCallback)
            .build()
        DbProvider.override(db)

        // upReadTime 受此开关控制
        AppConfig.enableReadRecord = true
    }

    @After
    fun tearDown() {
        DbProvider.reset()
        AppDatabase.dbCallback.skipSeedData = false
        db.close()
    }

    private fun record(device: String, book: String, time: Long, lastRead: Long = 0L) =
        ReadRecord(deviceId = device, bookName = book, readTime = time, lastRead = lastRead)

    private fun book(name: String) = Book(name = name, author = "作者", bookUrl = "url-$name")

    /** 本机该书的行 */
    private fun myRow(bookName: String) =
        db.readRecordDao.all.firstOrNull { it.deviceId == myDevice && it.bookName == bookName }

    /** resetData 之后触发一次落库，并把 readStartTime 拨回去使增量可预期 */
    private fun settle() {
        ReadBook.readStartTime = System.currentTimeMillis()
        ReadBook.upReadTime()
        // upReadTime 走单线程 executor，等它跑完
        TimeUnit.MILLISECONDS.sleep(500)
    }

    // ------------------------------------------------------------ AC-1 / AC-2

    @Test
    fun `打开书后本机行不吸收其它设备时长`() {
        db.readRecordDao.insert(record(myDevice, "书", 100 * 60_000L))
        db.readRecordDao.insert(record("对端设备", "书", 50 * 60_000L))

        ReadBook.resetData(book("书"))
        settle()

        val mine = myRow("书")
        assertTrue("本机行必须存在（否则断言会退化成假通过）", mine != null)
        val delta = mine!!.readTime - 100 * 60_000L
        assertTrue(
            "本机行只应在自己 100 分钟基础上增加本次阅读（约 0），" +
                "实际=${mine.readTime}ms，增量=${delta}ms；若接近 50 分钟说明吸收了其它设备时长",
            delta >= 0 && delta < 60_000L
        )
    }

    @Test
    fun `对端时长更大时也不被吸收`() {
        db.readRecordDao.insert(record(myDevice, "书", 10 * 60_000L))
        db.readRecordDao.insert(record("对端设备", "书", 999 * 60_000L))

        ReadBook.resetData(book("书"))
        settle()

        val mine = myRow("书")
        assertTrue("本机行必须存在", mine != null)
        assertTrue(
            "本机行不应被对端的 999 分钟顶上去，实际=${mine!!.readTime}ms",
            mine.readTime < 60 * 60_000L
        )
    }

    // ------------------------------------------------------------ AC-3

    @Test
    fun `resetData 重置 readStartTime`() {
        ReadBook.readStartTime = System.currentTimeMillis() - 3_600_000L
        val before = ReadBook.readStartTime

        ReadBook.resetData(book("书"))

        val after = ReadBook.readStartTime
        assertTrue(
            "resetData 后 readStartTime 应推进到当前时刻，否则换书会把上一本的间隔计入新书",
            after > before
        )
        assertTrue(
            "readStartTime 与当前时间差应小于 5 秒",
            System.currentTimeMillis() - after < 5_000L
        )
    }
}
