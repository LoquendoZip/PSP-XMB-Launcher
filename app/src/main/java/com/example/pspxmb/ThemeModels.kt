package com.example.pspxmb

data class ThemeManifest(
    val id: String,
    val name: String,
    val author: String,
    val version: Int,
    val background: String?,
    val animation: String,
    val primary: Int,
    val secondary: Int,
    val text: Int,
    val moveSound: String?,
    val selectSound: String?,
    val backSound: String?,
    val font: String?
)

data class ThemeEntry(
    val manifest: ThemeManifest,
    val directory: java.io.File
)
