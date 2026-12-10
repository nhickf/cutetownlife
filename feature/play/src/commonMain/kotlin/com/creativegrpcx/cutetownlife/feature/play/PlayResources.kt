package com.creativegrpcx.cutetownlife.feature.play

/** Reads a file from the app's resources ("files/atlas/atlas.json"); composeApp provides it. */
fun interface PlayResources {
    suspend fun read(path: String): ByteArray
}
