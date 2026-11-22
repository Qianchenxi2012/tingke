package com.tingke.demo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 纸质视觉的圆角令牌。整体克制：纸片几乎方角，只有浮层按钮稍圆。
 */
object TingkeShapes {
    /** 纸片、胶带 */
    val Paper = RoundedCornerShape(2.dp)

    /** 垫在下面的第二张纸 */
    val PaperLift = RoundedCornerShape(3.dp)

    /** 拍立得 */
    val Card = RoundedCornerShape(5.dp)

    /** 浮层按钮 / chip */
    val Button = RoundedCornerShape(12.dp)

    val shapes = Shapes(
        extraSmall = Paper,
        small = PaperLift,
        medium = Card,
        large = Button,
        extraLarge = Button
    )
}

/** 拍立得专用：照片窗口 */
val PhotoShape = RoundedCornerShape(2.dp)
