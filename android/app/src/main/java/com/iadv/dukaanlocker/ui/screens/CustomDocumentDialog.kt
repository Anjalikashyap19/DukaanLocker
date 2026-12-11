package com.iadv.dukaanlocker.ui.screens

import android.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*

@Composable
fun CustomDocumentDialog(
    onDismiss: () -> Unit,
    onUpload: (documentName: String) -> Unit,
    selectedFileName: String? = null,
    onChooseFile: () -> Unit
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    var documentName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBg,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CloudUpload,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    AppStrings.get(lang, "Add Custom Document"),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    AppStrings.get(lang, "Enter the document name and choose a PDF file to upload."),
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )

                OutlinedTextField(
                    value = documentName,
                    onValueChange = { documentName = it },
                    label = { Text(AppStrings.get(lang, "Document Name"), color = colors.textSecondary) },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = colors.primary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.textSecondary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primary,
                        focusedLeadingIconColor = colors.primary,
                        unfocusedLeadingIconColor = colors.primary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedButton(
                    onClick = onChooseFile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Icon(
                        Icons.Default.FileOpen,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (selectedFileName != null) selectedFileName
                        else AppStrings.get(lang, "Choose File"),
                        color = if (selectedFileName != null) colors.textPrimary else colors.textSecondary,
                        fontSize = 14.sp
                    )
                }

                Text(
                    AppStrings.get(lang, "Only PDF files up to 10MB are allowed."),
                    fontSize = 12.sp,
                    color = colors.textSecondary.copy(alpha = 0.6f)
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        AppStrings.get(lang, "Cancel"),
                        fontWeight = FontWeight.SemiBold, color = colors.textPrimary
                    )
                }
                Button(
                    onClick = { onUpload(documentName.trim()) },
                    enabled = documentName.isNotBlank() && selectedFileName != null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    // Same treatment as the Upload button on the document card:
                    // tinted forest-green fill, matching border, green content.
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.uploadGreen.copy(alpha = 0.1f),
                        contentColor = colors.uploadGreen,
                        disabledContainerColor = colors.uploadGreen.copy(alpha = 0.06f),
                        disabledContentColor = colors.uploadGreen.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.dp, colors.uploadGreen.copy(alpha = 0.5f))
                ) {
                    Text(AppStrings.get(lang, "Upload"), fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
