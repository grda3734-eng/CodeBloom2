package com.example.strikezone.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.strikezone.engine.GameEngine
import com.example.strikezone.engine.ViewModelAnimState
import com.example.strikezone.engine.WeaponMounts
import com.example.strikezone.model.MeleeId
import com.example.strikezone.model.SkinId
import com.example.strikezone.model.WeaponId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal object ShowcaseAndViewModelRenderer {
    private val overlayProj = FloatArray(16)
    private val overlayIdentity = FloatArray(16).apply { Mat4.identity(this) }

    fun renderLobbyShowcase(
        aspect: Float,
        prims: PrimitiveLibrary,
        tex: TextureStore,
        glbWeapons: Map<WeaponId, GlbWeaponModel>,
        pbr: PbrProgram,
        dc: DrawContext,
        timeSec: Float
    ) {
        val isLoadout = GameEngine.lobbyViewMode == "loadout"
        Matrix.perspectiveM(overlayProj, 0, if (isLoadout) 42f else 46f, max(0.5f, aspect), 0.05f, 24f)

        pbr.beginFrame(
            vp = overlayProj,
            lightSpace = overlayIdentity,
            camX = 0f, camY = 0f, camZ = 0f,
            sunDirX = 0.58f, sunDirY = 0.68f, sunDirZ = 0.45f,
            sunR = 1.15f, sunG = 1.08f, sunB = 0.96f,
            skyR = 0.38f, skyG = 0.48f, skyB = 0.64f,
            gndR = 0.24f, gndG = 0.22f, gndB = 0.20f,
            fogR = 0f, fogG = 0f, fogB = 0f,
            fogDensity = 0f,
            shadowsEnabled = false,
            shadowTexId = tex.whiteTexId,
            timeSec = timeSec,
            muzzleX = 0f, muzzleY = 0.4f, muzzleZ = -0.8f,
            muzzleR = 0f, muzzleG = 0f, muzzleB = 0f
        )

        val skin = GameEngine.selectedSkin
        val showMelee = GameEngine.lobbyShowcaseMode == "melee"

        if (isLoadout) {
            // Turntable pedestal beneath weapon inspect
            drawTurntableDisc(0.22f, -0.44f, -1.32f, 0.52f, prims, tex, pbr, dc)

            val root = FloatArray(16)
            Mat4.makeTranslation(root, 0.22f, 0.02f + GameEngine.lobbyWeaponBobY, -1.06f)
            Mat4.rotateY(root, GameEngine.lobbyAnchorYaw + GameEngine.lobbyWeaponSpinY + PI.toFloat() * 0.45f, dc.tmpMat, dc.scratch)
            Mat4.rotateX(root, 0.08f, dc.tmpMat, dc.scratch)
            Mat4.rotateZ(root, -0.06f, dc.tmpMat, dc.scratch)

            if (showMelee) {
                val mId = GameEngine.selectedMelee
                val scale = if (mId == MeleeId.KATANA) 0.95f else 1.45f
                Mat4.scale(root, scale, scale, scale)
                val parts = WeaponBlueprintFactory.meleeParts[mId].orEmpty()
                RendererDrawHelpers.drawModelParts(parts, root, skin, prims, tex, pbr, dc)
            } else {
                val wId = GameEngine.selectedWeapon
                val scale = when (wId) {
                    WeaponId.AWP -> 1.02f
                    WeaponId.AKS_TACTICAL -> 1.12f
                    WeaponId.DEAGLE -> 1.58f
                    else -> 1.24f
                }
                Mat4.scale(root, scale, scale, scale)
                val glb = glbWeapons[wId]?.takeIf { it.isLoaded }
                if (glb != null) {
                    glb.draw(root, skin, pbr, dc)
                } else {
                    val parts = WeaponBlueprintFactory.weaponParts[wId].orEmpty()
                    RendererDrawHelpers.drawModelParts(parts, root, skin, prims, tex, pbr, dc)
                }
            }
            return
        }

        // Main Lobby: Ghost Tactical Operator standing on hexagonal/circular stage
        val stageX = 0.02f
        val stageY = -1.16f
        val stageZ = -3.35f
        drawTurntableDisc(stageX, stageY, stageZ, 1.08f, prims, tex, pbr, dc)

        val bodyRoot = FloatArray(16)
        Mat4.makeTranslation(bodyRoot, stageX, stageY + 0.06f, stageZ)
        Mat4.rotateY(bodyRoot, GameEngine.lobbyAnchorYaw, dc.tmpMat, dc.scratch)
        val breathe = sin(timeSec * 1.9f) * 0.008f

        fun drawOpPart(
            shape: PrimitiveShape,
            parent: FloatArray,
            sx: Float, sy: Float, sz: Float,
            px: Float, py: Float, pz: Float,
            rx: Float, ry: Float, rz: Float,
            surface: SurfaceTextures,
            tr: Float = 1f, tg: Float = 1f, tb: Float = 1f,
            met: Float = 0.1f, rough: Float = 0.8f
        ) {
            Mat4.copy(dc.model, parent)
            Mat4.translate(dc.model, px, py, pz)
            Mat4.applyEulerXYZ(dc.model, rx, ry, rz, dc.tmpMat, dc.scratch)
            Mat4.scale(dc.model, sx, sy, sz)
            Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
            pbr.setObject(
                dc.model, dc.normalMat3, surface.albedoTexId, surface.pbrTexId,
                tintR = tr, tintG = tg, tintB = tb, metalness = met, roughness = rough, bumpScale = 0.25f
            )
            prims.get(shape).draw()
        }

        // Combat legs & boots
        for (side in -1..1 step 2) {
            val xOff = side * 0.135f
            val legAngle = side * 0.06f
            drawOpPart(PrimitiveShape.TAPERED_LIMB, bodyRoot, 0.17f, 0.48f, 0.18f, xOff, 0.66f, 0f, 0f, 0f, legAngle, tex.urbanCamo)
            drawOpPart(PrimitiveShape.CHAMFER_CUBE, bodyRoot, 0.12f, 0.12f, 0.12f, xOff, 0.46f, 0.045f, 0f, 0f, 0f, tex.polymer)
            drawOpPart(PrimitiveShape.TAPERED_LIMB, bodyRoot, 0.145f, 0.42f, 0.155f, xOff * 1.06f, 0.25f, 0f, 0f, 0f, 0f, tex.urbanCamo)
            drawOpPart(PrimitiveShape.CHAMFER_CUBE, bodyRoot, 0.13f, 0.13f, 0.26f, xOff * 1.06f, 0.065f, 0.045f, 0f, 0f, 0f, tex.boot)
        }

        // Upper body + Plate Carrier + Pouches
        val upperRoot = FloatArray(16)
        Mat4.copy(upperRoot, bodyRoot)
        Mat4.translate(upperRoot, 0f, 0.96f + breathe, 0f)
        drawOpPart(PrimitiveShape.ARMOR_PLATE, upperRoot, 0.46f, 0.58f, 0.29f, 0f, 0.25f, 0f, 0f, 0f, 0f, tex.urbanCamo)
        drawOpPart(PrimitiveShape.ARMOR_PLATE, upperRoot, 0.51f, 0.46f, 0.34f, 0f, 0.27f, 0.012f, 0f, 0f, 0f, tex.molleVestBlue, 0.85f, 0.9f, 0.95f, 0.2f, 0.7f)
        drawOpPart(PrimitiveShape.CHAMFER_CUBE, upperRoot, 0.34f, 0.38f, 0.17f, 0f, 0.26f, -0.21f, 0f, 0f, 0f, tex.molleVestBlue)
        drawOpPart(PrimitiveShape.CHAMFER_CUBE, upperRoot, 0.14f, 0.12f, 0.09f, -0.12f, 0.14f, 0.18f, 0f, 0f, 0f, tex.polymer)
        drawOpPart(PrimitiveShape.CHAMFER_CUBE, upperRoot, 0.14f, 0.12f, 0.09f, 0.12f, 0.14f, 0.18f, 0f, 0f, 0f, tex.polymer)

        // Ghost Skull Balaclava + Helmet + Gold Accent Trim + Visor
        drawOpPart(PrimitiveShape.TAC_HEAD, upperRoot, 0.27f, 0.29f, 0.28f, 0f, 0.72f, 0.01f, 0f, 0f, 0f, tex.ghostMask)
        drawOpPart(PrimitiveShape.TAC_HELMET, upperRoot, 0.32f, 0.25f, 0.33f, 0f, 0.78f, 0f, 0f, 0f, 0f, tex.polymer, 0.52f, 0.58f, 0.68f, 0.35f, 0.45f)
        drawOpPart(PrimitiveShape.CHAMFER_CUBE, upperRoot, 0.21f, 0.058f, 0.065f, 0f, 0.78f, 0.15f, 0f, 0f, 0f, tex.visor, 1f, 1f, 1f, 0.7f, 0.16f)

        // Arms & Equipped Weapon/Melee Showcase Pose
        drawOpPart(PrimitiveShape.TAPERED_LIMB, upperRoot, 0.12f, 0.32f, 0.12f, -0.28f, 0.34f, 0.06f, 0.75f, 0f, -0.18f, tex.urbanCamo)
        drawOpPart(PrimitiveShape.TAPERED_LIMB, upperRoot, 0.1f, 0.28f, 0.1f, -0.22f, 0.18f, 0.24f, 1.32f, 0.28f, 0f, tex.tacticalGlove)
        drawOpPart(PrimitiveShape.TAPERED_LIMB, upperRoot, 0.12f, 0.32f, 0.12f, 0.28f, 0.34f, 0.08f, 0.85f, 0f, 0.22f, tex.urbanCamo)
        drawOpPart(PrimitiveShape.TAPERED_LIMB, upperRoot, 0.1f, 0.28f, 0.1f, 0.12f, 0.2f, 0.3f, 1.38f, -0.45f, 0f, tex.tacticalGlove)

        val wepRoot = FloatArray(16)
        Mat4.copy(wepRoot, upperRoot)
        if (showMelee) {
            Mat4.translate(wepRoot, -0.24f, 0.14f, 0.36f)
            Mat4.applyEulerXYZ(wepRoot, 1.15f, -0.2f, -0.35f, dc.tmpMat, dc.scratch)
            val mParts = WeaponBlueprintFactory.meleeParts[GameEngine.selectedMelee].orEmpty()
            RendererDrawHelpers.drawModelParts(mParts, wepRoot, skin, prims, tex, pbr, dc)
        } else {
            Mat4.translate(wepRoot, -0.02f, 0.22f, 0.36f)
            Mat4.applyEulerXYZ(wepRoot, 0.22f, -1.18f, -0.12f, dc.tmpMat, dc.scratch)
            val wId = GameEngine.selectedWeapon
            val glb = glbWeapons[wId]?.takeIf { it.isLoaded }
            if (glb != null) {
                glb.draw(wepRoot, skin, pbr, dc)
            } else {
                val wParts = WeaponBlueprintFactory.weaponParts[wId].orEmpty()
                RendererDrawHelpers.drawModelParts(wParts, wepRoot, skin, prims, tex, pbr, dc)
            }
        }
    }

    private fun drawTurntableDisc(
        x: Float, y: Float, z: Float, radius: Float,
        prims: PrimitiveLibrary, tex: TextureStore, pbr: PbrProgram, dc: DrawContext
    ) {
        Mat4.makeTranslation(dc.model, x, y, z)
        Mat4.scale(dc.model, radius * 2f, 0.08f, radius * 2f)
        Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
        pbr.setObject(
            dc.model, dc.normalMat3, tex.darkSteel.albedoTexId, tex.darkSteel.pbrTexId,
            tintR = 0.72f, tintG = 0.78f, tintB = 0.9f, metalness = 0.8f, roughness = 0.32f
        )
        prims.get(PrimitiveShape.CYLINDER).draw()

        Mat4.makeTranslation(dc.model, x, y + 0.042f, z)
        Mat4.rotateX(dc.model, PI.toFloat() * 0.5f, dc.tmpMat, dc.scratch)
        Mat4.scale(dc.model, radius * 2.02f, radius * 2.02f, 0.06f)
        Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
        pbr.setObject(
            dc.model, dc.normalMat3, tex.brass.albedoTexId, tex.brass.pbrTexId,
            emissiveR = 0.42f, emissiveG = 0.28f, emissiveB = 0.05f, metalness = 0.9f, roughness = 0.2f
        )
        prims.get(PrimitiveShape.RING).draw()
    }

    fun renderFirstPersonViewModel(
        aspect: Float,
        vm: ViewModelAnimState,
        prims: PrimitiveLibrary,
        tex: TextureStore,
        glbWeapons: Map<WeaponId, GlbWeaponModel>,
        pbr: PbrProgram,
        dc: DrawContext,
        timeSec: Float
    ) {
        if (!vm.visible) return

        Matrix.perspectiveM(overlayProj, 0, max(32f, GameEngine.cameraFov * 0.85f), max(0.5f, aspect), 0.02f, 6f)

        val mIntensity = GameEngine.muzzleLightIntensity
        val mColR = if (GameEngine.muzzleLightMythic) 0.55f * mIntensity else 1.0f * mIntensity
        val mColG = if (GameEngine.muzzleLightMythic) 0.38f * mIntensity else 0.72f * mIntensity
        val mColB = if (GameEngine.muzzleLightMythic) 1.0f * mIntensity else 0.35f * mIntensity

        pbr.beginFrame(
            vp = overlayProj,
            lightSpace = overlayIdentity,
            camX = 0f, camY = 0f, camZ = 0f,
            sunDirX = 0.48f, sunDirY = 0.76f, sunDirZ = 0.42f,
            sunR = 1.12f, sunG = 1.08f, sunB = 0.98f,
            skyR = 0.42f, skyG = 0.5f, skyB = 0.62f,
            gndR = 0.22f, gndG = 0.2f, gndB = 0.18f,
            fogR = 0f, fogG = 0f, fogB = 0f,
            fogDensity = 0f,
            shadowsEnabled = false,
            shadowTexId = tex.whiteTexId,
            timeSec = timeSec,
            muzzleX = vm.posX, muzzleY = vm.posY + 0.05f, muzzleZ = vm.posZ - 0.55f,
            muzzleR = mColR, muzzleG = mColG, muzzleB = mColB
        )

        val wepRoot = FloatArray(16)
        Mat4.makeTranslation(wepRoot, vm.posX, vm.posY, vm.posZ)
        Mat4.applyEulerXYZ(wepRoot, vm.rotX, vm.rotY, vm.rotZ, dc.tmpMat, dc.scratch)

        val skin = GameEngine.selectedSkin

        when (vm.slot) {
            3 -> {
                RendererDrawHelpers.drawModelParts(WeaponBlueprintFactory.medkitParts, wepRoot, skin, prims, tex, pbr, dc)
                drawFirstPersonArm(-0.14f, -0.14f, 0.24f, -0.045f, -0.02f, 0.03f, hasWatch = true, prims, tex, pbr, dc, wepRoot)
                drawFirstPersonArm(0.14f, -0.14f, 0.24f, 0.045f, -0.02f, 0.03f, hasWatch = false, prims, tex, pbr, dc, wepRoot)
            }
            2 -> {
                val mount = WeaponMounts.MELEE_MOUNTS.getValue(vm.meleeId)
                val parts = WeaponBlueprintFactory.meleeParts[vm.meleeId].orEmpty()
                RendererDrawHelpers.drawModelParts(parts, wepRoot, skin, prims, tex, pbr, dc)
                drawFirstPersonArm(
                    0.16f, -0.17f, 0.26f,
                    mount.rightGripPos.x, mount.rightGripPos.y, mount.rightGripPos.z,
                    hasWatch = false, prims, tex, pbr, dc, wepRoot
                )
                drawFirstPersonArm(
                    -0.28f, -0.2f, 0.18f,
                    vm.leftHandX, vm.leftHandY, vm.leftHandZ,
                    hasWatch = true, prims, tex, pbr, dc, wepRoot
                )
            }
            else -> {
                val mount = WeaponMounts.WEAPON_MOUNTS.getValue(vm.weaponId)
                val glb = glbWeapons[vm.weaponId]?.takeIf { it.isLoaded }
                if (glb != null) {
                    glb.draw(
                        rootMat = wepRoot,
                        skin = skin,
                        pbr = pbr,
                        dc = dc,
                        anim = vm,
                        chargingRestZ = mount.chargingRestZ,
                        magRestX = mount.magRestPos.x,
                        magRestY = mount.magRestPos.y,
                        magRestZ = mount.magRestPos.z
                    )
                } else {
                    val parts = WeaponBlueprintFactory.weaponParts[vm.weaponId].orEmpty()
                    RendererDrawHelpers.drawPartSubtleCharging(
                        parts = parts,
                        rootMat = wepRoot,
                        skin = skin,
                        prims = prims,
                        tex = tex,
                        pbr = pbr,
                        dc = dc,
                        anim = vm,
                        chargingRestZ = mount.chargingRestZ,
                        magRestX = mount.magRestPos.x,
                        magRestY = mount.magRestPos.y,
                        magRestZ = mount.magRestPos.z
                    )
                }

                if (vm.shellVisible) {
                    val shellRoot = FloatArray(16)
                    Mat4.copy(shellRoot, wepRoot)
                    Mat4.translate(shellRoot, vm.shellX, vm.shellY, vm.shellZ)
                    Mat4.rotateX(shellRoot, vm.shellRotX, dc.tmpMat, dc.scratch)
                    RendererDrawHelpers.drawModelParts(WeaponBlueprintFactory.shotgunShellParts, shellRoot, skin, prims, tex, pbr, dc)
                }

                // Right grip hand
                drawFirstPersonArm(
                    0.16f, -0.18f, 0.26f,
                    mount.rightGripPos.x, mount.rightGripPos.y, mount.rightGripPos.z,
                    hasWatch = false, prims, tex, pbr, dc, wepRoot
                )
                // Left dynamic support / reload / charging hand (with Ghost Tactical Watch)
                drawFirstPersonArm(
                    -0.21f, -0.18f, 0.16f,
                    vm.leftHandX, vm.leftHandY, vm.leftHandZ,
                    hasWatch = true, prims, tex, pbr, dc, wepRoot
                )
            }
        }
    }

    private fun drawFirstPersonArm(
        shoulderX: Float, shoulderY: Float, shoulderZ: Float,
        handX: Float, handY: Float, handZ: Float,
        hasWatch: Boolean,
        prims: PrimitiveLibrary,
        tex: TextureStore,
        pbr: PbrProgram,
        dc: DrawContext,
        parent: FloatArray
    ) {
        val dx = handX - shoulderX
        val dy = handY - shoulderY
        val dz = handZ - shoulderZ
        val dist = max(0.06f, hypot(dx.toDouble(), hypot(dy.toDouble(), dz.toDouble())).toFloat())
        val mx = (shoulderX + handX) * 0.5f
        val my = (shoulderY + handY) * 0.5f
        val mz = (shoulderZ + handZ) * 0.5f

        val yaw = atan2(dx, dz)
        val horiz = hypot(dx, dz)
        val pitch = -atan2(dy, max(1e-4f, horiz))

        val armMat = FloatArray(16)
        Mat4.copy(armMat, parent)
        Mat4.translate(armMat, mx, my, mz)
        Mat4.rotateY(armMat, yaw, dc.tmpMat, dc.scratch)
        Mat4.rotateX(armMat, pitch, dc.tmpMat, dc.scratch)

        // Rolled tactical sleeve forearm
        Mat4.copy(dc.model, armMat)
        Mat4.translate(dc.model, 0f, 0f, -dist * 0.08f)
        Mat4.rotateX(dc.model, PI.toFloat() * 0.5f, dc.tmpMat, dc.scratch)
        Mat4.scale(dc.model, 0.078f, dist * 0.65f, 0.078f)
        Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
        pbr.setObject(dc.model, dc.normalMat3, tex.urbanCamo.albedoTexId, tex.urbanCamo.pbrTexId, metalness = 0.05f, roughness = 0.88f)
        prims.get(PrimitiveShape.TAPERED_LIMB).draw()

        // Exposed wrist / forearm skin band
        Mat4.copy(dc.model, armMat)
        Mat4.translate(dc.model, 0f, 0f, dist * 0.26f)
        Mat4.rotateX(dc.model, PI.toFloat() * 0.5f, dc.tmpMat, dc.scratch)
        Mat4.scale(dc.model, 0.062f, dist * 0.25f, 0.062f)
        Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
        pbr.setObject(dc.model, dc.normalMat3, tex.forearmSkin.albedoTexId, tex.forearmSkin.pbrTexId, metalness = 0.02f, roughness = 0.82f)
        prims.get(PrimitiveShape.CYLINDER).draw()

        if (hasWatch) {
            Mat4.copy(dc.model, armMat)
            Mat4.translate(dc.model, 0f, 0f, dist * 0.24f)
            Mat4.scale(dc.model, 0.068f, 0.068f, 0.022f)
            Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
            pbr.setObject(dc.model, dc.normalMat3, tex.darkSteel.albedoTexId, tex.darkSteel.pbrTexId, metalness = 0.75f, roughness = 0.35f)
            prims.get(PrimitiveShape.CHAMFER_CUBE).draw()

            Mat4.copy(dc.model, armMat)
            Mat4.translate(dc.model, 0f, 0.036f, dist * 0.24f)
            Mat4.scale(dc.model, 0.036f, 0.008f, 0.036f)
            Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
            pbr.setObject(dc.model, dc.normalMat3, tex.watchDial.albedoTexId, tex.watchDial.pbrTexId, emissiveR = 0.08f, emissiveG = 0.32f, emissiveB = 0.48f, metalness = 0.2f, roughness = 0.2f)
            prims.get(PrimitiveShape.CYLINDER).draw()
        }

        // Gloved hand gripping point
        Mat4.copy(dc.model, parent)
        Mat4.translate(dc.model, handX, handY, handZ)
        Mat4.scale(dc.model, 0.066f, 0.058f, 0.082f)
        Mat4.computeNormalMatrix3x3(dc.normalMat3, dc.model)
        pbr.setObject(dc.model, dc.normalMat3, tex.tacticalGlove.albedoTexId, tex.tacticalGlove.pbrTexId, metalness = 0.1f, roughness = 0.82f)
        prims.get(PrimitiveShape.CHAMFER_CUBE).draw()
    }
}
