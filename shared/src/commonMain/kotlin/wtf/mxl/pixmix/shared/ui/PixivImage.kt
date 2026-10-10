package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

@Composable
fun PixivImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    imageModifier: Modifier = Modifier,
) {
    var retry by remember(url) { mutableStateOf(0) }
    var status by remember(url, retry) { mutableStateOf(ImageStatus.Loading) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (url.isNullOrBlank()) {
            Icon(
                Icons.Filled.BrokenImage,
                contentDescription = "Изображение недоступно",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            key(url, retry) {
                AsyncImage(
                    model = url,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize().then(imageModifier),
                    contentScale = contentScale,
                    onState = {
                        status = when (it) {
                            is AsyncImagePainter.State.Success -> ImageStatus.Ready
                            is AsyncImagePainter.State.Error -> ImageStatus.Failed
                            else -> ImageStatus.Loading
                        }
                    },
                )
            }
            when (status) {
                ImageStatus.Loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                ImageStatus.Failed -> Surface(color = MaterialTheme.colorScheme.surface, shape = androidx.compose.foundation.shape.CircleShape) {
                    IconButton(onClick = { retry++ }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Не удалось загрузить изображение. Повторить")
                    }
                }
                ImageStatus.Ready -> Unit
            }
        }
    }
}

private enum class ImageStatus { Loading, Ready, Failed }
