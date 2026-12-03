/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.mechanics.compose.modifier

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ApproachLayoutModifierNode
import androidx.compose.ui.layout.ApproachMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastIsFinite
import com.android.mechanics.ManagedMotionValue
import com.android.mechanics.debug.DebugMotionValueNode
import com.android.mechanics.effects.RevealOnThreshold
import com.android.mechanics.spec.Mapping
import com.android.mechanics.spec.MotionSpec
import com.android.mechanics.spec.builder.ComposeMotionBuilderContext
import com.android.mechanics.spec.builder.fixedSpatialValueSpec
import com.android.mechanics.spec.builder.motionBuilderContext
import com.android.mechanics.spec.builder.spatialMotionSpec
import kotlin.math.roundToInt

/**
 * This component remains hidden until its target height meets a minimum threshold. At that point,
 * it reveals itself by animating its height from 0 to the current target height.
 */
fun Modifier.verticalTactileSurfaceReveal(
    deltaY: Float = 0f,
    revealOnThreshold: RevealOnThreshold = DefaultRevealOnThreshold,
    label: String? = null,
): Modifier =
    this then
        VerticalTactileSurfaceRevealElement(
            deltaY = deltaY,
            revealOnThreshold = revealOnThreshold,
            label = label,
        )

private val DefaultRevealOnThreshold = RevealOnThreshold()

private data class VerticalTactileSurfaceRevealElement(
    val deltaY: Float,
    val revealOnThreshold: RevealOnThreshold,
    val label: String?,
) : ModifierNodeElement<VerticalTactileSurfaceRevealNode>() {
    override fun create(): VerticalTactileSurfaceRevealNode =
        VerticalTactileSurfaceRevealNode(
            deltaY = deltaY,
            revealOnThreshold = revealOnThreshold,
            label = label,
        )

    override fun update(node: VerticalTactileSurfaceRevealNode) {
        check(node.deltaY == deltaY) { "Cannot update deltaY from ${node.deltaY} to $deltaY" }
        node.update(revealOnThreshold = revealOnThreshold)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tactileSurfaceReveal"
        properties["deltaY"] = deltaY
        properties["revealOnThreshold"] = revealOnThreshold
        properties["label"] = label
    }
}

private class VerticalTactileSurfaceRevealNode(
    val deltaY: Float,
    private var revealOnThreshold: RevealOnThreshold,
    private val label: String?,
) : DelegatingNode(), ApproachLayoutModifierNode, CompositionLocalConsumerModifierNode {
    // These properties are calculated during the lookahead pass (`lookAheadMeasure`) to
    // orchestrate the reveal animation. They are guaranteed to be updated before `approachMeasure`
    // is called.
    private var lookAheadHeight by mutableFloatStateOf(Float.NaN)
    private var layoutOffsetY by mutableFloatStateOf(Float.NaN)
    private lateinit var revealHeight: ManagedMotionValue
    private var debugNode: DebugMotionValueNode? = null

    /**
     * The [MotionDriver] that controls the parent's motion, used to determine the reveal
     * animation's progress.
     *
     * It is initialized in `onAttach` and is safe to use in all subsequent measure passes.
     */
    private lateinit var motionDriver: MotionDriver

    private lateinit var motionBuilderContext: ComposeMotionBuilderContext

    override fun onAttach() {
        motionDriver = findMotionDriver()
        motionBuilderContext = motionBuilderContext()
        revealHeight =
            motionDriver.maxHeightDriven(
                spec = derivedStateOf(::spec)::value,
                label = "TactileSurfaceReveal(${label.orEmpty()})",
            )
        debugNode = delegate(DebugMotionValueNode(revealHeight))
    }

    fun update(revealOnThreshold: RevealOnThreshold) {
        this.revealOnThreshold = revealOnThreshold
    }

    override fun onDetach() {
        debugNode?.let { undelegate(it) }
        debugNode = null
        revealHeight.dispose()
        lookAheadHeight = Float.NaN
        layoutOffsetY = Float.NaN
    }

    private fun spec(): MotionSpec {
        val targetHeight = lookAheadHeight
        val start = layoutOffsetY
        if (targetHeight.isNaN() || start.isNaN()) {
            return MotionSpec.InitiallyUndefined
        }
        return when (motionDriver.verticalState) {
            MotionDriver.State.MinValue -> {
                motionBuilderContext.fixedSpatialValueSpec(0f)
            }
            MotionDriver.State.Transition -> {
                motionBuilderContext.spatialMotionSpec(Mapping.Zero) {
                    between(
                        start = start,
                        end = start + targetHeight,
                        effect = revealOnThreshold,
                    )
                }
            }
            MotionDriver.State.MaxValue -> {
                motionBuilderContext.fixedSpatialValueSpec(targetHeight)
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        return if (isLookingAhead) {
            lookAheadMeasure(measurable, constraints)
        } else {
            measurable.measure(constraints).run { layout(width, height) { place(IntOffset.Zero) } }
        }
    }

    private fun MeasureScope.lookAheadMeasure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val targetHeight = placeable.height.toFloat()
        lookAheadHeight = targetHeight
        return layout(placeable.width, placeable.height) {
            layoutOffsetY = with(motionDriver) { driverOffset() }.y + deltaY
            placeable.place(IntOffset.Zero)
        }
    }

    override fun isMeasurementApproachInProgress(lookaheadSize: IntSize): Boolean {
        return !lookAheadHeight.isNaN() &&
            (motionDriver.verticalState == MotionDriver.State.Transition || !revealHeight.isStable)
    }

    override fun ApproachMeasureScope.approachMeasure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        return measurable.measure(constraints).run {
            layout(width, height) {
                placeWithLayer(IntOffset.Zero) {
                    val revealHeightOutput = validRevealHeightOrNull() ?: return@placeWithLayer
                    val constrainedHeight =
                        constraints.constrainHeight(revealHeightOutput.roundToInt()).toFloat()

                    if (constrainedHeight != lookAheadHeight) {
                        approachGraphicsLayer(constrainedHeight)
                    }
                }
            }
        }
    }

    private fun validRevealHeightOrNull(): Float? {
        val height = lookAheadHeight
        if (height.isNaN()) return null
        return revealHeight.output.takeIf { it.fastIsFinite() }?.fastCoerceIn(0f, height)
    }

    private fun GraphicsLayerScope.approachGraphicsLayer(revealHeight: Float) {
        translationY = (revealHeight - lookAheadHeight) / 2f
        clip = true
        val cornerMaxSize = revealOnThreshold.cornerMaxSize.toPx()
        val radius =
            if (cornerMaxSize != 0f) {
                (revealHeight / 2f).fastCoerceAtMost(cornerMaxSize)
            } else {
                0f
            }
        shape =
            TactileSurfaceRevealShape(
                offsetY = -translationY,
                heightRevealed = revealHeight,
                radius = radius,
            )
        val fullyVisibleMinHeight = revealOnThreshold.minSize.toPx()
        if (fullyVisibleMinHeight != 0f) {
            val revealAlpha = (revealHeight / fullyVisibleMinHeight).fastCoerceAtLeast(0f)
            if (revealAlpha < 1f) {
                alpha = revealAlpha
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        }
    }
}

private data class TactileSurfaceRevealShape(
    private val offsetY: Float,
    private val heightRevealed: Float,
    private val radius: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val rect =
            Rect(
                left = 0f,
                top = offsetY,
                right = size.width,
                bottom = offsetY + heightRevealed,
            )
        return if (radius > 0f) {
            Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
        } else {
            Outline.Rectangle(rect)
        }
    }
}
