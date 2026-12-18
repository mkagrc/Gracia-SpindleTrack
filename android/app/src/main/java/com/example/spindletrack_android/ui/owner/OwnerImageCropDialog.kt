package com.example.spindletrack_android.ui.owner

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.owner.OwnerProfileRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

private sealed interface CropPreviewState {
    data object Loading : CropPreviewState
    data class Ready(val bitmap: Bitmap) : CropPreviewState
    data class Failed(val message: String) : CropPreviewState
}

@Composable
fun OwnerImageCropDialog(
    state: OwnerShopProfileUiState,
    viewModel: OwnerShopProfileViewModel
) {
    val source = state.cropSource ?: return
    val sourceBytes = source.bytes
    val latestState = rememberUpdatedState(state)
    val viewportDp = OwnerProfileRules.VIEWPORT_DP.dp
    val viewportPx = with(LocalDensity.current) { viewportDp.toPx() }

    val previewState by produceState<CropPreviewState>(
        initialValue = CropPreviewState.Loading,
        key1 = sourceBytes
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching { ProfileImageProcessor.decodeBitmap(sourceBytes) }
                .fold(
                    onSuccess = { CropPreviewState.Ready(it) },
                    onFailure = { error ->
                        CropPreviewState.Failed(
                            error.message?.takeIf { it.isNotBlank() }
                                ?: OwnerProfileRules.IMAGE_LOAD_ERROR
                        )
                    }
                )
        }
    }

    Dialog(
        onDismissRequest = { if (!state.isCropping) viewModel.cancelCrop() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.owner_profile_crop_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.owner_profile_crop_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { if (!state.isCropping) viewModel.cancelCrop() },
                        enabled = !state.isCropping,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.owner_profile_crop_close)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (val preview = previewState) {
                        CropPreviewState.Loading -> {
                            Box(
                                modifier = Modifier.size(viewportDp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        is CropPreviewState.Failed -> {
                            Surface(
                                modifier = Modifier.size(viewportDp),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Box(
                                    modifier = Modifier.padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preview.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        is CropPreviewState.Ready -> {
                            CropViewport(
                                bitmap = preview.bitmap,
                                state = state,
                                viewModel = viewModel,
                                viewportDp = viewportDp,
                                viewportPx = viewportPx,
                                latestState = latestState
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.owner_profile_crop_zoom),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = state.cropZoom.coerceIn(1f, 3f),
                                    onValueChange = { newZoom ->
                                        val zoom = newZoom.coerceIn(1f, 3f)
                                        val clamped = OwnerProfileRules.clampOffset(
                                            offsetX = state.cropOffsetX,
                                            offsetY = state.cropOffsetY,
                                            zoom = zoom,
                                            rotation = state.cropRotation,
                                            width = preview.bitmap.width,
                                            height = preview.bitmap.height,
                                            viewport = viewportPx
                                        )
                                        viewModel.onCropStateChange(
                                            zoom = zoom,
                                            rotation = state.cropRotation,
                                            offsetX = clamped.first,
                                            offsetY = clamped.second
                                        )
                                    },
                                    enabled = !state.isCropping,
                                    valueRange = 1f..3f,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.owner_profile_crop_zoom_value,
                                        state.cropZoom
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val nextRotation = (state.cropRotation + 90) % 360
                                    viewModel.onCropStateChange(
                                        zoom = state.cropZoom,
                                        rotation = nextRotation,
                                        offsetX = 0f,
                                        offsetY = 0f
                                    )
                                },
                                enabled = !state.isCropping,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Text(stringResource(R.string.owner_profile_crop_rotate))
                            }
                        }
                    }

                    if (!state.cropError.isNullOrBlank()) {
                        Text(
                            text = state.cropError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = viewModel::cancelCrop,
                        enabled = !state.isCropping,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.owner_profile_crop_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { viewModel.applyCrop(viewportPx) },
                        enabled = previewState is CropPreviewState.Ready && !state.isCropping,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        if (state.isCropping) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.owner_profile_crop_applying))
                        } else {
                            Text(stringResource(R.string.owner_profile_crop_apply))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CropViewport(
    bitmap: Bitmap,
    state: OwnerShopProfileUiState,
    viewModel: OwnerShopProfileViewModel,
    viewportDp: Dp,
    viewportPx: Float,
    latestState: State<OwnerShopProfileUiState>
) {
    Canvas(
        modifier = Modifier
            .size(viewportDp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .pointerInput(bitmap, state.cropRotation, state.cropZoom) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val current = latestState.value
                    if (!current.isCropping) {
                        val clamped = OwnerProfileRules.clampOffset(
                            offsetX = current.cropOffsetX + dragAmount.x,
                            offsetY = current.cropOffsetY + dragAmount.y,
                            zoom = current.cropZoom,
                            rotation = current.cropRotation,
                            width = bitmap.width,
                            height = bitmap.height,
                            viewport = viewportPx
                        )
                        viewModel.onCropStateChange(
                            zoom = current.cropZoom,
                            rotation = current.cropRotation,
                            offsetX = clamped.first,
                            offsetY = clamped.second
                        )
                    }
                }
            }
    ) {
        drawRect(Color.White)
        val crop = OwnerProfileRules.computePixelCrop(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            rotation = state.cropRotation,
            zoom = state.cropZoom,
            offsetX = state.cropOffsetX,
            offsetY = state.cropOffsetY,
            viewport = size.width
        )
        if (crop.width <= 0.0 || crop.height <= 0.0) return@Canvas
        val scale = (size.width / crop.width).toFloat()
        val centerX = crop.x + crop.width / 2.0 - bitmap.width / 2.0
        val centerY = crop.y + crop.height / 2.0 - bitmap.height / 2.0
        val rad = Math.toRadians(state.cropRotation.toDouble())
        val cosValue = cos(rad)
        val sinValue = sin(rad)
        val rotatedCenterX = (centerX * cosValue - centerY * sinValue).toFloat()
        val rotatedCenterY = (centerX * sinValue + centerY * cosValue).toFloat()
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val paint = android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG or
                    android.graphics.Paint.FILTER_BITMAP_FLAG
            )
            native.save()
            native.translate(size.width / 2f, size.height / 2f)
            native.scale(scale, scale)
            native.rotate(state.cropRotation.toFloat())
            native.translate(-rotatedCenterX, -rotatedCenterY)
            native.drawBitmap(bitmap, -(bitmap.width / 2f), -(bitmap.height / 2f), paint)
            native.restore()
        }
    }
}
