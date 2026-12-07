package com.example.strikezone.render

import android.opengl.GLES30
import android.util.Log

internal object GlShaderCompiler {
    fun linkProgram(vertSrc: String, fragSrc: String, tag: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc, "$tag-VS")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc, "$tag-FS")
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StrikeZoneGL", "Program link failed ($tag): ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String, tag: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StrikeZoneGL", "Shader compile failed ($tag): ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}

class SkyProgram {
    val programId: Int
    private val uInvProj: Int
    private val uCamWorld: Int
    private val uSunDir: Int
    private val uSkyTop: Int
    private val uSkyBottom: Int
    private val uFogColor: Int

    init {
        val vs = """
            #version 300 es
            precision highp float;
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec3 normal;
            layout(location = 2) in vec2 uv;
            out vec2 vNdc;
            void main() {
                vNdc = position.xy * 2.0;
                gl_Position = vec4(vNdc, 0.9999, 1.0);
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision highp float;
            in vec2 vNdc;
            uniform mat4 uInvProj;
            uniform mat4 uCamWorld;
            uniform vec3 uSunDir;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyBottom;
            uniform vec3 uFogColor;
            out vec4 fragColor;

            void main() {
                vec4 clipPos = vec4(vNdc, -1.0, 1.0);
                vec4 viewRay = uInvProj * clipPos;
                vec3 worldDir = normalize((uCamWorld * vec4(normalize(viewRay.xyz / viewRay.w), 0.0)).xyz);
                float h = clamp(worldDir.y, -0.25, 1.0);
                vec3 sky = mix(uFogColor, mix(uSkyBottom, uSkyTop, pow(max(0.0, h), 0.62)), smoothstep(-0.18, 0.14, h));

                float sunDot = max(0.0, dot(worldDir, normalize(uSunDir)));
                float sunHalo = pow(sunDot, 22.0) * 0.42;
                float sunDisk = smoothstep(0.9982, 0.9995, sunDot) * 1.45;
                sky += vec3(1.0, 0.94, 0.80) * (sunHalo + sunDisk);

                // ACES Filmic
                vec3 x = sky;
                vec3 mapped = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
                fragColor = vec4(pow(mapped, vec3(1.0 / 2.2)), 1.0);
            }
        """.trimIndent()

        programId = GlShaderCompiler.linkProgram(vs, fs, "Sky")
        uInvProj = GLES30.glGetUniformLocation(programId, "uInvProj")
        uCamWorld = GLES30.glGetUniformLocation(programId, "uCamWorld")
        uSunDir = GLES30.glGetUniformLocation(programId, "uSunDir")
        uSkyTop = GLES30.glGetUniformLocation(programId, "uSkyTop")
        uSkyBottom = GLES30.glGetUniformLocation(programId, "uSkyBottom")
        uFogColor = GLES30.glGetUniformLocation(programId, "uFogColor")
    }

    fun setUniforms(
        invProj: FloatArray,
        camWorld: FloatArray,
        sunDirX: Float, sunDirY: Float, sunDirZ: Float,
        skyTopR: Float, skyTopG: Float, skyTopB: Float,
        skyBotR: Float, skyBotG: Float, skyBotB: Float,
        fogR: Float, fogG: Float, fogB: Float
    ) {
        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(uInvProj, 1, false, invProj, 0)
        GLES30.glUniformMatrix4fv(uCamWorld, 1, false, camWorld, 0)
        GLES30.glUniform3f(uSunDir, sunDirX, sunDirY, sunDirZ)
        GLES30.glUniform3f(uSkyTop, skyTopR, skyTopG, skyTopB)
        GLES30.glUniform3f(uSkyBottom, skyBotR, skyBotG, skyBotB)
        GLES30.glUniform3f(uFogColor, fogR, fogG, fogB)
    }

    fun dispose() = GLES30.glDeleteProgram(programId)
}

class ShadowProgram {
    val programId: Int
    private val uLightSpace: Int
    private val uModel: Int

    init {
        val vs = """
            #version 300 es
            precision highp float;
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec3 normal;
            layout(location = 2) in vec2 uv;
            uniform mat4 uLightSpace;
            uniform mat4 uModel;
            void main() {
                gl_Position = uLightSpace * uModel * vec4(position, 1.0);
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision highp float;
            void main() {}
        """.trimIndent()

        programId = GlShaderCompiler.linkProgram(vs, fs, "Shadow")
        uLightSpace = GLES30.glGetUniformLocation(programId, "uLightSpace")
        uModel = GLES30.glGetUniformLocation(programId, "uModel")
    }

    fun setLightSpace(lightSpace: FloatArray) {
        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(uLightSpace, 1, false, lightSpace, 0)
    }

    fun setModel(model: FloatArray) {
        GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
    }

    fun dispose() = GLES30.glDeleteProgram(programId)
}

class PbrProgram {
    val programId: Int
    private val uVP: Int
    private val uModel: Int
    private val uNormalMatrix: Int
    private val uLightSpace: Int
    private val uCameraPos: Int
    private val uSunDir: Int
    private val uSunColor: Int
    private val uSkyColor: Int
    private val uGroundColor: Int
    private val uFogColor: Int
    private val uFogDensity: Int
    private val uMap: Int
    private val uPbrMap: Int
    private val uShadowMap: Int
    private val uTint: Int
    private val uEmissive: Int
    private val uOpacity: Int
    private val uMetalness: Int
    private val uRoughness: Int
    private val uBumpScale: Int
    private val uShadowsEnabled: Int
    private val uIsWater: Int
    private val uTime: Int
    private val uMuzzlePos: Int
    private val uMuzzleColor: Int

    init {
        val vs = """
            #version 300 es
            precision highp float;
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec3 normal;
            layout(location = 2) in vec2 uv;

            uniform mat4 uVP;
            uniform mat4 uModel;
            uniform mat3 uNormalMatrix;
            uniform mat4 uLightSpace;

            out vec2 vUv;
            out vec3 vNormal;
            out vec3 vWorldPos;
            out vec4 vLightSpacePos;

            void main() {
                vec4 wp = uModel * vec4(position, 1.0);
                vWorldPos = wp.xyz;
                vNormal = normalize(uNormalMatrix * normal);
                vUv = uv;
                vLightSpacePos = uLightSpace * wp;
                gl_Position = uVP * wp;
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision highp float;

            in vec2 vUv;
            in vec3 vNormal;
            in vec3 vWorldPos;
            in vec4 vLightSpacePos;

            uniform sampler2D uMap;
            uniform sampler2D uPbrMap;
            uniform sampler2D uShadowMap;
            uniform vec3 uCameraPos;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uSkyColor;
            uniform vec3 uGroundColor;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uTint;
            uniform vec3 uEmissive;
            uniform float uOpacity;
            uniform float uMetalness;
            uniform float uRoughness;
            uniform float uBumpScale;
            uniform int uShadowsEnabled;
            uniform int uIsWater;
            uniform float uTime;
            uniform vec3 uMuzzlePos;
            uniform vec3 uMuzzleColor;

            out vec4 fragColor;

            vec3 perturbNormal(vec3 N, vec3 V, vec2 texcoord, vec2 normalXY) {
                vec3 dp1 = dFdx(-V);
                vec3 dp2 = dFdy(-V);
                vec2 duv1 = dFdx(texcoord);
                vec2 duv2 = dFdy(texcoord);
                vec3 dp2perp = cross(dp2, N);
                vec3 dp1perp = cross(N, dp1);
                vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
                vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
                float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-6);
                vec2 nxy = (normalXY * 2.0 - 1.0) * uBumpScale;
                float nz = sqrt(max(0.01, 1.0 - dot(nxy, nxy)));
                mat3 tbn = mat3(T * invmax, B * invmax, N);
                return normalize(tbn * vec3(nxy, nz));
            }

            float computeShadow(vec3 N, vec3 L) {
                if (uShadowsEnabled == 0) return 1.0;
                vec3 proj = vLightSpacePos.xyz / max(0.0001, vLightSpacePos.w);
                proj = proj * 0.5 + 0.5;
                if (proj.z > 1.0 || proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0) return 1.0;
                float bias = max(0.0009, 0.0032 * (1.0 - max(0.0, dot(N, L))));
                float texel = 1.0 / 1024.0;
                float shadow = 0.0;
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        float d = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel).r;
                        shadow += (proj.z - bias > d) ? 0.34 : 1.0;
                    }
                }
                return shadow / 9.0;
            }

            void main() {
                vec2 sampleUv = vUv;
                if (uIsWater == 1) {
                    sampleUv += vec2(uTime * 0.035, uTime * 0.022);
                }

                vec4 texel = texture(uMap, sampleUv);
                vec4 pbrSample = texture(uPbrMap, sampleUv);
                vec3 albedoSrgb = texel.rgb * uTint;
                vec3 albedo = pow(max(albedoSrgb, vec3(0.0001)), vec3(2.2));

                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 N0 = normalize(vNormal);
                if (!gl_FrontFacing) N0 = -N0;
                vec3 N = (uBumpScale > 0.01) ? perturbNormal(N0, V, sampleUv, pbrSample.xy) : N0;

                float rough = clamp(uRoughness * (0.55 + pbrSample.z * 0.85), 0.05, 0.99);
                float ao = mix(0.65, 1.0, pbrSample.w);

                vec3 L = normalize(uSunDir);
                vec3 H = normalize(L + V);
                float ndotl = max(0.0, dot(N, L));
                float ndotv = max(0.001, dot(N, V));
                float ndoth = max(0.0, dot(N, H));

                vec3 F0 = mix(vec3(0.04), albedo, uMetalness);
                float fresnelPow = pow(1.0 - max(0.0, dot(H, V)), 5.0);
                vec3 F = F0 + (1.0 - F0) * fresnelPow;

                float alpha = rough * rough;
                float a2 = alpha * alpha;
                float denom = ndoth * ndoth * (a2 - 1.0) + 1.0;
                float D = a2 / max(0.001, 3.14159 * denom * denom);
                float k = (rough + 1.0);
                k = (k * k) / 8.0;
                float G = (ndotl / (ndotl * (1.0 - k) + k)) * (ndotv / (ndotv * (1.0 - k) + k));
                vec3 spec = (D * G * F) / max(0.001, 4.0 * ndotl * ndotv);

                vec3 kD = (vec3(1.0) - F) * (1.0 - uMetalness);
                vec3 diff = kD * albedo / 3.14159;

                float shadow = computeShadow(N0, L);
                vec3 direct = (diff + spec) * uSunColor * ndotl * shadow;

                // Hemisphere + subtle rim specular environment
                float hemi = N.y * 0.5 + 0.5;
                vec3 env = mix(uGroundColor, uSkyColor, hemi);
                vec3 ambient = env * albedo * 0.85 * ao;
                vec3 refl = F0 * env * (1.0 - rough * 0.72) * 0.55;

                // Dynamic Muzzle Light
                vec3 pToLight = uMuzzlePos - vWorldPos;
                float distSq = dot(pToLight, pToLight);
                float mAtten = 1.0 / (1.0 + distSq * 0.22);
                vec3 mL = normalize(pToLight + vec3(0.0001));
                float mNdotL = max(0.0, dot(N, mL));
                vec3 muzzleLit = albedo * uMuzzleColor * mNdotL * mAtten * 2.2;

                vec3 color = ambient + direct + refl + muzzleLit + uEmissive;

                if (uFogDensity > 0.0001) {
                    float dist = length(uCameraPos - vWorldPos);
                    float fogFactor = clamp(1.0 - exp(-uFogDensity * uFogDensity * dist * dist), 0.0, 0.92);
                    color = mix(color, uFogColor, fogFactor);
                }

                // ACES Filmic tone mapping & gamma
                vec3 mapped = clamp((color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14), 0.0, 1.0);
                vec3 outSrgb = pow(mapped, vec3(1.0 / 2.2));
                fragColor = vec4(outSrgb, uOpacity * texel.a);
            }
        """.trimIndent()

        programId = GlShaderCompiler.linkProgram(vs, fs, "Pbr")
        uVP = GLES30.glGetUniformLocation(programId, "uVP")
        uModel = GLES30.glGetUniformLocation(programId, "uModel")
        uNormalMatrix = GLES30.glGetUniformLocation(programId, "uNormalMatrix")
        uLightSpace = GLES30.glGetUniformLocation(programId, "uLightSpace")
        uCameraPos = GLES30.glGetUniformLocation(programId, "uCameraPos")
        uSunDir = GLES30.glGetUniformLocation(programId, "uSunDir")
        uSunColor = GLES30.glGetUniformLocation(programId, "uSunColor")
        uSkyColor = GLES30.glGetUniformLocation(programId, "uSkyColor")
        uGroundColor = GLES30.glGetUniformLocation(programId, "uGroundColor")
        uFogColor = GLES30.glGetUniformLocation(programId, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(programId, "uFogDensity")
        uMap = GLES30.glGetUniformLocation(programId, "uMap")
        uPbrMap = GLES30.glGetUniformLocation(programId, "uPbrMap")
        uShadowMap = GLES30.glGetUniformLocation(programId, "uShadowMap")
        uTint = GLES30.glGetUniformLocation(programId, "uTint")
        uEmissive = GLES30.glGetUniformLocation(programId, "uEmissive")
        uOpacity = GLES30.glGetUniformLocation(programId, "uOpacity")
        uMetalness = GLES30.glGetUniformLocation(programId, "uMetalness")
        uRoughness = GLES30.glGetUniformLocation(programId, "uRoughness")
        uBumpScale = GLES30.glGetUniformLocation(programId, "uBumpScale")
        uShadowsEnabled = GLES30.glGetUniformLocation(programId, "uShadowsEnabled")
        uIsWater = GLES30.glGetUniformLocation(programId, "uIsWater")
        uTime = GLES30.glGetUniformLocation(programId, "uTime")
        uMuzzlePos = GLES30.glGetUniformLocation(programId, "uMuzzlePos")
        uMuzzleColor = GLES30.glGetUniformLocation(programId, "uMuzzleColor")
    }

    fun beginFrame(
        vp: FloatArray,
        lightSpace: FloatArray,
        camX: Float, camY: Float, camZ: Float,
        sunDirX: Float, sunDirY: Float, sunDirZ: Float,
        sunR: Float, sunG: Float, sunB: Float,
        skyR: Float, skyG: Float, skyB: Float,
        gndR: Float, gndG: Float, gndB: Float,
        fogR: Float, fogG: Float, fogB: Float,
        fogDensity: Float,
        shadowsEnabled: Boolean,
        shadowTexId: Int,
        timeSec: Float,
        muzzleX: Float, muzzleY: Float, muzzleZ: Float,
        muzzleR: Float, muzzleG: Float, muzzleB: Float
    ) {
        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(uVP, 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(uLightSpace, 1, false, lightSpace, 0)
        GLES30.glUniform3f(uCameraPos, camX, camY, camZ)
        GLES30.glUniform3f(uSunDir, sunDirX, sunDirY, sunDirZ)
        GLES30.glUniform3f(uSunColor, sunR, sunG, sunB)
        GLES30.glUniform3f(uSkyColor, skyR, skyG, skyB)
        GLES30.glUniform3f(uGroundColor, gndR, gndG, gndB)
        GLES30.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uFogDensity, fogDensity)
        GLES30.glUniform1i(uShadowsEnabled, if (shadowsEnabled) 1 else 0)
        GLES30.glUniform1f(uTime, timeSec)
        GLES30.glUniform3f(uMuzzlePos, muzzleX, muzzleY, muzzleZ)
        GLES30.glUniform3f(uMuzzleColor, muzzleR, muzzleG, muzzleB)
        GLES30.glUniform1i(uMap, 0)
        GLES30.glUniform1i(uPbrMap, 1)
        GLES30.glUniform1i(uShadowMap, 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTexId)
    }

    fun setObject(
        model: FloatArray,
        normalMat3: FloatArray,
        albedoTexId: Int,
        pbrTexId: Int,
        tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f,
        emissiveR: Float = 0f, emissiveG: Float = 0f, emissiveB: Float = 0f,
        opacity: Float = 1f,
        metalness: Float = 0.1f,
        roughness: Float = 0.7f,
        bumpScale: Float = 0.25f,
        isWater: Boolean = false
    ) {
        GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES30.glUniformMatrix3fv(uNormalMatrix, 1, false, normalMat3, 0)
        GLES30.glUniform3f(uTint, tintR, tintG, tintB)
        GLES30.glUniform3f(uEmissive, emissiveR, emissiveG, emissiveB)
        GLES30.glUniform1f(uOpacity, opacity)
        GLES30.glUniform1f(uMetalness, metalness)
        GLES30.glUniform1f(uRoughness, roughness)
        GLES30.glUniform1f(uBumpScale, bumpScale)
        GLES30.glUniform1i(uIsWater, if (isWater) 1 else 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, albedoTexId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pbrTexId)
    }

    fun dispose() = GLES30.glDeleteProgram(programId)
}

class UnlitProgram {
    val programId: Int
    private val uVP: Int
    private val uModel: Int
    private val uMap: Int
    private val uColor: Int
    private val uOpacity: Int

    init {
        val vs = """
            #version 300 es
            precision highp float;
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec3 normal;
            layout(location = 2) in vec2 uv;
            uniform mat4 uVP;
            uniform mat4 uModel;
            out vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = uVP * uModel * vec4(position, 1.0);
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform sampler2D uMap;
            uniform vec3 uColor;
            uniform float uOpacity;
            out vec4 fragColor;
            void main() {
                vec4 t = texture(uMap, vUv);
                float a = t.a * uOpacity;
                if (a < 0.015) discard;
                fragColor = vec4(t.rgb * uColor, a);
            }
        """.trimIndent()

        programId = GlShaderCompiler.linkProgram(vs, fs, "Unlit")
        uVP = GLES30.glGetUniformLocation(programId, "uVP")
        uModel = GLES30.glGetUniformLocation(programId, "uModel")
        uMap = GLES30.glGetUniformLocation(programId, "uMap")
        uColor = GLES30.glGetUniformLocation(programId, "uColor")
        uOpacity = GLES30.glGetUniformLocation(programId, "uOpacity")
    }

    fun begin(vp: FloatArray) {
        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(uVP, 1, false, vp, 0)
        GLES30.glUniform1i(uMap, 0)
    }

    fun setObject(model: FloatArray, texId: Int, r: Float, g: Float, b: Float, opacity: Float) {
        GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES30.glUniform3f(uColor, r, g, b)
        GLES30.glUniform1f(uOpacity, opacity)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    }

    fun dispose() = GLES30.glDeleteProgram(programId)
}
