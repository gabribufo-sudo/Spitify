package com.gabribu.spitify.playback

import android.content.Context

/**
 * Internal music-analysis facade bundling the offline TFLite instrument classifier
 * (`spitify_instruments_v1.tflite`) and spectral stem routing without exposing any
 * developer/training details to the UI.
 */
internal class SpitifyMusicIntelligenceEngine(context: Context? = null) {
    private val classifier = HybridInstrumentClassifier(context)

    fun reset() = classifier.reset()

    fun detectActiveInstruments(
        rtaBands: FloatArray,
        waveform: FloatArray = FloatArray(0),
        previousBands: FloatArray? = null,
    ): List<DetectedInstrumentState> = classifier.detect(rtaBands, waveform, previousBands)

    fun scoreFeatureVector(features: FloatArray): FloatArray = classifier.scoreFeatures(features)

    fun routeStemLevels(levels: Map<InstrumentKind, Float>): FloatArray =
        computeNativeStemLevels(levels)

    companion object {
        const val MODEL_ASSET_NAME: String = HybridInstrumentClassifier.ASSET_NAME
    }
}
