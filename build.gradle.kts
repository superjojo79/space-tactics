plugins {
    id("com.android.application") version "9.5.3" apply false
    // Kotlin est volontairement plafonné : l'extracteur CodeQL (codeql-action) ne prend
    // pas encore en charge les versions 2.4.30 et supérieures (dont 2.5.0).
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
}
