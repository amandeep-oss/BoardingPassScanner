/*
 * Copyright 2020 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.mlkit.md.camera

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

abstract class FrameProcessorBase<T> : FrameProcessor {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val busy = AtomicBoolean()
    private var buffer = ByteArray(0)

    override fun process(data: ByteBuffer, frameMetadata: FrameMetadata, graphicOverlay: GraphicOverlay) {
        // CameraSource immediately recycles the callback buffer. Copy only accepted
        // frames, and drop arrivals during detection instead of queueing stale images.
        val size = frameMetadata.width * frameMetadata.height * 3 / 2
        if (!shouldProcess() || data.limit() < size || !busy.compareAndSet(false, true)) return
        if (buffer.size != size) buffer = ByteArray(size)
        data.duplicate().apply { rewind() }.get(buffer)
        scope.launch {
            try {
                val results = detectInImage(buffer, frameMetadata)
                withContext(Dispatchers.Main) { onSuccess(results, graphicOverlay) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onFailure(error)
            } finally {
                busy.set(false)
            }
        }
    }

    override fun stop() = scope.cancel()

    protected open fun shouldProcess() = true

    protected abstract suspend fun detectInImage(bytes: ByteArray, metadata: FrameMetadata): T

    protected abstract fun onSuccess(results: T, graphicOverlay: GraphicOverlay)

    protected abstract fun onFailure(e: Exception)
}
