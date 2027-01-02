package com.ashmeet.hyperlauncher.renderer

import android.util.Log

private const val TAG = "Renderers"
@Suppress("unused")
object Renderers {
    private val renderers: MutableList<RendererInterface> = mutableListOf()
    private var currentRenderer: RendererInterface? = null
    private var isInitialized: Boolean = false

    fun init(
        reset: Boolean = false
    ) {
        if (isInitialized && !reset) return
        isInitialized = true

        if (reset) {
            renderers.clear()
            currentRenderer = null
        }
    }

    /**
     * Get the current list of renderers
     */
    fun getRenderers(): List<RendererInterface> = renderers

    fun addRenderer(renderer: RendererInterface): Boolean {
        return if (renderers.any { it.getUniqueIdentifier() == renderer.getUniqueIdentifier() }) {
            Log.w(TAG, "The unique identifier of this renderer (${renderer.getRendererName()} - ${renderer.getUniqueIdentifier()}) conflicts with an already loaded renderer. " +
                    "Normally, this shouldn't happen. You deliberately caused this conflict, didn't you, user?")
            false
        } else {
            renderers.add(renderer)
            Log.i(TAG, "Renderer loaded: ${renderer.getRendererName()} (${renderer.getRendererId()} - ${renderer.getUniqueIdentifier()})")
            true
        }
    }

    /**
     * Get current selected renderer
     */
    fun getCurrentRenderer(): RendererInterface {
        if (!isInitialized) throw IllegalStateException("Uninitialized renderer!")
        return currentRenderer ?: throw IllegalStateException("Current renderer not set")
    }

    /**
     * Get current selected renderer or null if uninitialized/unset
     */
    fun getCurrentRendererOrNull(): RendererInterface? = currentRenderer

    /**
     * Set current selected renderer instance
     */
    fun setCurrentRenderer(renderer: RendererInterface?) {
        currentRenderer = renderer
    }

    /**
     * Select current renderer by unique identifier or ID
     */
    fun setCurrentRenderer(uniqueIdentifier: String): Boolean {
        val found = renderers.firstOrNull {
            it.getUniqueIdentifier() == uniqueIdentifier || it.getRendererId() == uniqueIdentifier
        }
        if (found != null) {
            currentRenderer = found
            return true
        }
        return false
    }
}
