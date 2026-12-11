package com.example.musicplayerwidget.ui

import androidx.compose.runtime.Composable
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import com.example.musicplayerwidget.MusicWidgetContent
import com.example.musicplayerwidget.data.repository.SongRepository

/**
 * Android Studio Vorschau des echten Glance-Widget-Layouts ([MusicWidgetContent]),
 * damit Vorschau und Widget nicht auseinanderlaufen.
 */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 280, heightDp = 100)
@Composable
fun MusicWidgetContentPreview() {
    MusicWidgetContent(song = SongRepository.getAllSongs().firstOrNull(), isPlaying = true)
}
