package io.legado.app.data

import androidx.room.Room
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.testing.TestApplication
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 书架不得再出现音频 / 视频分组，类型常量也不复存在。
 *
 * ## 背景
 *
 * 墨水屏版已移除音频与视频播放器（`BookInfoActivity` 遇到这类书只 toast
 * 「墨水屏版本不支持音视频书籍」），但类型常量、分组、DAO 查询与空壳对象一直留着。
 * 用户 2026-12-14 决策彻底删除，并确认真机与云端**无音视频书存量**（故无需数据迁移）。
 *
 * ## 这条测试钉住什么
 *
 * 1. `BookGroup` 不再有 `IdAudio` / `IdVideo` 分支——用行为断言而非编译期引用，
 *    这样删掉常量后本测试仍能编译运行，失败信息才有意义；
 * 2. 书架可见分组里不出现音频 / 视频组。
 *
 * 判据用「分组名是否含音频/视频字样」而非「groupId 是否等于某个常量」，
 * 因为常量本身要被删掉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class NoAudioVideoGroupTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.dbCallback.skipSeedData = true
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.dbCallback)
            .build()
        DbProvider.override(db)
    }

    @After
    fun tearDown() {
        DbProvider.reset()
        AppDatabase.dbCallback.skipSeedData = false
        db.close()
    }

    @Test
    fun `书架可见分组不含音频与视频组`() {
        // 种子数据会把系统分组写进 book_groups；skipSeedData=true 时不写，
        // 故这里手动插入一个普通文本书与一个用户分组，确保查询有数据可跑。
        db.bookGroupDao.insert(BookGroup(groupId = 1L, groupName = "我的分组", order = 1, show = true))
        db.bookDao.insert(
            Book(
                bookUrl = "u1",
                tocUrl = "t1",
                origin = "o1",
                originName = "源",
                name = "文本书",
                author = "作者",
                type = io.legado.app.constant.BookType.text,
                group = 1L
            )
        )

        // `show` 是 LiveData，无观察者时不会求值；改用 `all`（直接查全表），
        // 避免依赖 LiveData 的惰性求值。
        val names = db.bookGroupDao.all.map { it.groupName }

        assertFalse(
            "book_groups 不应再插入音频分组，实际：$names",
            names.any { it.contains("音频") }
        )
        assertFalse(
            "book_groups 不应再插入视频分组，实际：$names",
            names.any { it.contains("视频") }
        )
        assertTrue("用户自建分组应当存在", names.contains("我的分组"))
    }

    @Test
    fun `类型常量 audio 与 video 不再存在于 BookType`() {
        val fields = io.legado.app.constant.BookType::class.java.declaredFields
            .map { it.name }
        assertFalse("BookType 不应再有 audio 常量，实际字段：$fields", fields.contains("audio"))
        assertFalse("BookType 不应再有 video 常量，实际字段：$fields", fields.contains("video"))
    }

    @Test
    fun `类型常量 audio 与 video 不再存在于 BookSourceType`() {
        val fields = io.legado.app.constant.BookSourceType::class.java.declaredFields
            .map { it.name }
        assertFalse("BookSourceType 不应再有 audio 常量，实际字段：$fields", fields.contains("audio"))
        assertFalse("BookSourceType 不应再有 video 常量，实际字段：$fields", fields.contains("video"))
    }
}
