package com.universaldownloader.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.universaldownloader.app.model.FileCategory

fun categoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.VIDEO -> Icons.Rounded.Videocam
    FileCategory.AUDIO -> Icons.Rounded.MusicNote
    FileCategory.IMAGE -> Icons.Rounded.Image
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf
    FileCategory.DOCUMENT -> Icons.Rounded.Description
    FileCategory.ARCHIVE -> Icons.Rounded.FolderZip
    FileCategory.OTHER -> Icons.Rounded.InsertDriveFile
}

fun categoryColor(category: FileCategory): Color = when (category) {
    FileCategory.VIDEO -> Color(0xFF2563EB)
    FileCategory.AUDIO -> Color(0xFF7C3AED)
    FileCategory.IMAGE -> Color(0xFF0891B2)
    FileCategory.PDF -> Color(0xFFDC2626)
    FileCategory.DOCUMENT -> Color(0xFF059669)
    FileCategory.ARCHIVE -> Color(0xFFD97706)
    FileCategory.OTHER -> Color(0xFF475569)
}

@Composable
fun FileTypeBadge(
    category: FileCategory,
    size: Dp = 44.dp
) {
    val tint = categoryColor(category)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.label,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}
