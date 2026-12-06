package io.legado.app.help.sync

import android.content.SharedPreferences

/**
 * 应用偏好的导出与应用。
 *
 * ## 为什么统一转成 String
 *
 * `SharedPreferences` 的值有 Boolean / Int / Long / Float / String / Set 等多种类型。
 * 若直接序列化成强类型 JSON，反序列化时会出现类型歧义（JSON 的数字不区分 Int/Long/Float，
 * 布尔与字符串在某些 GSON 配置下会互相转换）。统一以字符串作为交换格式后，
 * 写入时再按 [SyncPrefKeys.typeOf] 转回原始类型，行为完全确定。
 *
 * ## 只写白名单
 *
 * [apply] 收到的是远端载荷，属于**不可信输入**：可能来自旧版本、可能被手改、
 * 也可能因并发而带着陌生键。因此每一个键都要先过 [SyncPrefKeys.SYNCED] 校验，
 * 不在白名单里的一律丢弃，绝不因为「远端有这个键」就往本机写。
 */
object PrefSync {

    /**
     * 导出本机偏好中白名单覆盖的部分。
     *
     * 只包含本机**实际存在**的键——没设置过的键不会出现在结果里，
     * 这样对端应用时就能保留它自己的值，而不是被本机的默认值覆盖。
     */
    fun export(prefs: SharedPreferences): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (key in SyncPrefKeys.SYNCED) {
            val value = readAsString(prefs, key) ?: continue
            result[key] = value
        }
        return result
    }

    /**
     * 把远端偏好应用到本机，返回**实际写入的键数**。
     *
     * 规则：
     * - 只写 [SyncPrefKeys.SYNCED] 中的键，其余（含密码）一律忽略；
     * - 远端没有的键保持本机原值，不会被清空；
     * - 值与本机相同时不写，避免无谓的回调与磁盘写入；
     * - 单个键写入失败（脏值、类型不符）只跳过该键，不影响其它键。
     */
    fun apply(prefs: SharedPreferences, remote: Map<String, String>): Int {
        if (remote.isEmpty()) return 0
        var written = 0
        val editor = prefs.edit()
        var hasChange = false
        for ((key, raw) in remote) {
            val type = SyncPrefKeys.typeOf(key) ?: continue
            if (writeTyped(editor, prefs, key, raw, type)) {
                hasChange = true
                written++
            }
        }
        if (hasChange) {
            editor.apply()
        }
        return written
    }

    // ------------------------------------------------------------------
    // 内部实现
    // ------------------------------------------------------------------

    private fun readAsString(prefs: SharedPreferences, key: String): String? {
        val type = SyncPrefKeys.typeOf(key) ?: return null
        return runCatching {
            when (type) {
                SyncPrefKeys.Type.BOOLEAN -> {
                    // 键存在与否要区分：用 contains 判断，避免返回默认 false 造成误导出
                    if (!prefs.contains(key)) null else prefs.getBoolean(key, false).toString()
                }

                SyncPrefKeys.Type.INT -> {
                    if (!prefs.contains(key)) null else prefs.getInt(key, 0).toString()
                }

                SyncPrefKeys.Type.STRING -> prefs.getString(key, null)
            }
        }.getOrNull()
    }

    /**
     * 按类型写入。返回 true 表示确有变化。
     *
     * 用 `runCatching` 包住转换：远端值可能是脏的（例如 `fontScale` 收到 "abc"），
     * 此时跳过该键比让整轮同步失败更合理。
     */
    private fun writeTyped(
        editor: SharedPreferences.Editor,
        prefs: SharedPreferences,
        key: String,
        raw: String,
        type: SyncPrefKeys.Type
    ): Boolean {
        return runCatching {
            when (type) {
                SyncPrefKeys.Type.BOOLEAN -> {
                    val newValue = raw.toBooleanStrict()
                    val old = if (prefs.contains(key)) prefs.getBoolean(key, false) else null
                    if (old == newValue) return false
                    editor.putBoolean(key, newValue)
                    true
                }

                SyncPrefKeys.Type.INT -> {
                    val newValue = raw.toInt()
                    val old = if (prefs.contains(key)) prefs.getInt(key, 0) else null
                    if (old == newValue) return false
                    editor.putInt(key, newValue)
                    true
                }

                SyncPrefKeys.Type.STRING -> {
                    val old = prefs.getString(key, null)
                    if (old == raw) return false
                    editor.putString(key, raw)
                    true
                }
            }
        }.getOrDefault(false)
    }
}
