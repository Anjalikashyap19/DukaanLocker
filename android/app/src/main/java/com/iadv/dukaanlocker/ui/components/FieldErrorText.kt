package com.iadv.dukaanlocker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.theme.AppColors

/**
 * The one inline field error used across the auth screens: a single small error
 * icon followed by the message, so every screen shows the same indicator.
 *
 * Dark mode has no red, so the message sits on a lifted #45404F chip with bold
 * light text. That way it stands out from the body text on the page.
 */
@Composable
fun FieldErrorText(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .then(
                if (colors.isDark) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.border)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Error,
            contentDescription = null,
            tint = if (colors.isDark) colors.textPrimary else colors.error,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (colors.isDark) FontWeight.Medium else FontWeight.Normal,
            color = if (colors.isDark) colors.textPrimary else colors.error
        )
    }
}
