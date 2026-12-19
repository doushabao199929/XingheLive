package com.xinghe.livetv.data

/** 画面比例模式。 */
enum class AspectMode(val label: String) {
    /** 适应屏幕：完整显示画面，可能留有黑边。 */
    FIT("适应"),

    /** 铺满：等比放大裁切多余部分，填满播放区域。 */
    ZOOM("铺满"),

    /** 拉伸：不保持比例，拉伸填满播放区域。 */
    STRETCH("拉伸"),
}