package io.legado.app.constant

import androidx.annotation.IntDef

@Suppress("ConstPropertyName")
object BookSourceType {

    const val default = 0           // 0 文本
    const val image = 2            // 2 图片
    const val file = 3               // 3 只提供下载服务的网站

    @Target(AnnotationTarget.VALUE_PARAMETER)
    @Retention(AnnotationRetention.SOURCE)
    @IntDef(default, image, file)
    annotation class Type

}
