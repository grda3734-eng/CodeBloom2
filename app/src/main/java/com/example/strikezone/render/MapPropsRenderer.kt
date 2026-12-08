package com.example.strikezone.render

import android.content.Context
import com.example.strikezone.engine.MapBuildResult
import com.example.strikezone.engine.MapPropKind

internal class MapPropStore {
    private val models = HashMap<MapPropKind, GlbWeaponModel>(10)

    fun loadAll(context: Context, tex: TextureStore) {
        if (models.isNotEmpty()) return

        fun loadProp(kind: MapPropKind, spec: GlbNormalizeSpec) {
            val m = GlbWeaponModel()
            if (m.loadFromAssets(context, spec, tex.whiteTexId, tex.defaultPbrTexId)) {
                models[kind] = m
            }
        }

        loadProp(
            MapPropKind.BUS,
            GlbNormalizeSpec(
                assetName = "prop_bus.glb",
                scale = 1f,
                pivotX = 0.065f,
                pivotY = 0.008f,
                pivotZ = 0.03f,
                preRotYDeg = -90f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )

        val sportCar = GlbWeaponModel()
        if (
            sportCar.loadFromAssets(
                context,
                GlbNormalizeSpec(
                    assetName = "prop_sport_car.glb",
                    scale = 0.245f,
                    pivotX = -0.174f,
                    pivotY = -2.008f,
                    pivotZ = 0.004f,
                    preRotYDeg = 90f,
                    useNodeHierarchy = true,
                    maxTexDim = 512
                ),
                tex.whiteTexId,
                tex.defaultPbrTexId
            )
        ) {
            models[MapPropKind.SPORT_CAR_RED] = sportCar
            models[MapPropKind.SPORT_CAR_BLUE] = sportCar
        }

        loadProp(
            MapPropKind.CONTAINER_RED,
            GlbNormalizeSpec(
                assetName = "prop_container_red.glb",
                scale = 1f,
                pivotX = 0.031f,
                pivotY = 0.038f,
                pivotZ = 0.027f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
        loadProp(
            MapPropKind.CONTAINER_BLUE,
            GlbNormalizeSpec(
                assetName = "prop_container_blue.glb",
                scale = 1f,
                pivotX = 0.031f,
                pivotY = 0.038f,
                pivotZ = 0.027f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
        loadProp(
            MapPropKind.CONTAINER_GREEN,
            GlbNormalizeSpec(
                assetName = "prop_container_green.glb",
                scale = 1f,
                pivotX = 0.031f,
                pivotY = 0.038f,
                pivotZ = 0.027f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )

        loadProp(
            MapPropKind.OIL_BARREL,
            GlbNormalizeSpec(
                assetName = "prop_oil_barrel.glb",
                scale = 1.34f,
                pivotX = 0f,
                pivotY = 0f,
                pivotZ = 0f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
        loadProp(
            MapPropKind.WOOD_BARREL,
            GlbNormalizeSpec(
                assetName = "prop_wood_barrel.glb",
                scale = 0.69f,
                pivotX = 0f,
                pivotY = -0.004f,
                pivotZ = 0f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
        loadProp(
            MapPropKind.WOOD_CRATE,
            GlbNormalizeSpec(
                assetName = "prop_wood_crate.glb",
                scale = 4.1667f,
                pivotX = 0f,
                pivotY = 0f,
                pivotZ = 0f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
        loadProp(
            MapPropKind.CONCRETE_BARRIER,
            GlbNormalizeSpec(
                assetName = "prop_concrete_barrier.glb",
                scale = 1f,
                pivotX = 0f,
                pivotY = -0.001f,
                pivotZ = 0f,
                preRotYDeg = 0f,
                useNodeHierarchy = true,
                maxTexDim = 512
            )
        )
    }

    fun drawMapProps(
        map: MapBuildResult,
        pbr: PbrProgram,
        shadowProg: ShadowProgram?,
        dc: DrawContext,
        shadowPass: Boolean
    ) {
        val props = map.props
        if (props.isEmpty()) return

        for (i in props.indices) {
            val spec = props[i]
            val model = models[spec.kind]?.takeIf { it.isLoaded } ?: continue

            Mat4.makeTranslation(dc.groupRoot, spec.x, spec.y, spec.z)
            if (spec.rotY != 0f) {
                Mat4.rotateY(dc.groupRoot, spec.rotY, dc.tmpMat, dc.scratch)
            }
            if (spec.scaleX != 1f || spec.scaleY != 1f || spec.scaleZ != 1f) {
                Mat4.scale(dc.groupRoot, spec.scaleX, spec.scaleY, spec.scaleZ)
            }

            val paintOverride = when (spec.kind) {
                MapPropKind.SPORT_CAR_RED -> Triple(0.80f, 0.10f, 0.13f)
                MapPropKind.SPORT_CAR_BLUE -> Triple(0.11f, 0.56f, 0.74f)
                else -> null
            }

            model.drawProp(
                rootMat = dc.groupRoot,
                pbr = pbr,
                dc = dc,
                tintR = spec.tintR,
                tintG = spec.tintG,
                tintB = spec.tintB,
                primaryPaintOverride = paintOverride,
                shadowPass = shadowPass,
                shadowProg = shadowProg
            )
        }
    }

    fun dispose() {
        models.values.distinct().forEach { it.dispose() }
        models.clear()
    }
}
