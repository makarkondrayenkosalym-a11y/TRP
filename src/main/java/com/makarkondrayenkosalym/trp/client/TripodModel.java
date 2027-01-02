package com.makarkondrayenkosalym.trp.client;

import com.google.gson.*;
import com.makarkondrayenkosalym.trp.TRP;
import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * Blockbench tripod rig. The legs use a staggered tripod gait: two feet support
 * the body while the third swings forward, then the support pattern transfers.
 */
public final class TripodModel extends EntityModel<TripodEntity> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(TRP.MOD_ID, "tripod"), "main");
    private static final String GEO = "/assets/trp/geo/tripod_geometry.json.gz";
    private static final String UV = "/assets/trp/geo/tripod_uv.json";
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float STANCE = 0.64F;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart eyeLens;
    private final LegRig legA;
    private final LegRig legB;
    private final LegRig legC;
    private final ModelPart[] animated;
    private final float[][] rest;

    private static final class LegRig {
        private final ModelPart[] chain;
        private final boolean rotateAroundZ;
        private final float direction;

        private LegRig(ModelPart[] chain, boolean rotateAroundZ, float direction) {
            this.chain = chain;
            this.rotateAroundZ = rotateAroundZ;
            this.direction = direction;
        }
    }

    private record Step(float hip, float knee, float ankle, float lift, float impact) {
    }

    public TripodModel(ModelPart baked) {
        root = baked.getChild("bone");
        body = root.getChild("bone5");
        head = root.getChild("head");
        eyeLens = head.getChild("bone8");

        // Leg A: shoulder -> upper link -> knee -> ankle -> foot.
        ModelPart a0 = body.getChild("bone10");
        ModelPart a1 = a0.getChild("bone15");
        ModelPart a2 = a1.getChild("bone14");
        ModelPart a3 = a2.getChild("bone16");
        ModelPart a4 = a3.getChild("bone17");
        ModelPart a5 = a4.getChild("bone18");
        ModelPart a6 = a5.getChild("bone19");
        legA = new LegRig(new ModelPart[]{a0, a1, a2, a3, a4, a5, a6}, false, 1.0F);

        // Leg B is mirrored across the tripod. Its local X swing axis is reversed.
        ModelPart b0 = body.getChild("bone25");
        ModelPart b1 = b0.getChild("bone26");
        ModelPart b2 = b1.getChild("bone27");
        ModelPart b3 = b2.getChild("bone28");
        ModelPart b4 = b3.getChild("bone29");
        ModelPart b5 = b4.getChild("bone30");
        ModelPart b6 = b5.getChild("bone31");
        legB = new LegRig(new ModelPart[]{b0, b1, b2, b3, b4, b5, b6}, false, -1.0F);

        // Leg C sits on the third side; its swing plane is local Z, not X.
        ModelPart c0 = body.getChild("bone6");
        ModelPart c1 = c0.getChild("bone11");
        ModelPart c2 = c1.getChild("bone20");
        ModelPart c3 = c2.getChild("bone21");
        ModelPart c4 = c3.getChild("bone22");
        ModelPart c5 = c4.getChild("bone23");
        ModelPart c6 = c5.getChild("bone24");
        legC = new LegRig(new ModelPart[]{c0, c1, c2, c3, c4, c5, c6}, true, 1.0F);

        List<ModelPart> parts = new ArrayList<>();
        parts.add(body);
        parts.add(head);
        parts.addAll(Arrays.asList(legA.chain[1], legA.chain[4], legA.chain[6]));
        parts.addAll(Arrays.asList(legB.chain[1], legB.chain[4], legB.chain[6]));
        parts.addAll(Arrays.asList(legC.chain[1], legC.chain[4], legC.chain[6]));
        animated = parts.toArray(new ModelPart[0]);
        rest = new float[animated.length][];
        for (int i = 0; i < animated.length; i++) {
            rest[i] = pose(animated[i]);
        }
    }

    public static LayerDefinition createBodyLayer() {
        JsonObject model = read(GEO);
        JsonObject uvFile = read(UV);
        Map<String, JsonObject> groups = indexArray(model.getAsJsonArray("groups"));
        Map<String, JsonObject> cubes = indexArray(model.getAsJsonArray("elements"));
        Map<String, JsonObject> nodes = new HashMap<>();
        JsonArray outline = model.getAsJsonArray("outliner");
        for (JsonElement element : outline) {
            indexNode(element, nodes);
        }

        // Vanilla living-entity models place the foot baseline at 24 model pixels.
        // The 13.75 renderer scale is applied before the vanilla -1.501 translation,
        // so the Blockbench bottom must be mapped to that 24px baseline.
        float[] origin = vec(uvFile.getAsJsonArray("entityOrigin"));
        MeshDefinition mesh = new MeshDefinition();
        for (JsonElement element : outline) {
            buildGroup(element.getAsJsonObject(), mesh.getRoot(), origin, groups, cubes, nodes,
                    uvFile.getAsJsonObject("cubes"));
        }
        return LayerDefinition.create(mesh,
                uvFile.get("textureWidth").getAsInt(),
                uvFile.get("textureHeight").getAsInt());
    }

    private static Map<String, JsonObject> indexArray(JsonArray array) {
        Map<String, JsonObject> result = new HashMap<>();
        for (JsonElement element : array) {
            JsonObject object = element.getAsJsonObject();
            result.put(object.get("uuid").getAsString(), object);
        }
        return result;
    }

    private static void indexNode(JsonElement element, Map<String, JsonObject> result) {
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        result.put(object.get("uuid").getAsString(), object);
        if (object.has("children")) {
            for (JsonElement child : object.getAsJsonArray("children")) {
                indexNode(child, result);
            }
        }
    }

    private static void buildGroup(JsonObject node, PartDefinition parent, float[] parentPivot,
                                   Map<String, JsonObject> groups, Map<String, JsonObject> cubes,
                                   Map<String, JsonObject> nodes, JsonObject uv) {
        JsonObject data = groups.get(node.get("uuid").getAsString());
        if (data == null) {
            return;
        }
        float[] pivot = vec(data.getAsJsonArray("origin"));
        float[] off = offset(pivot, parentPivot);
        float[] rot = rotation(data.getAsJsonArray("rotation"));
        PartDefinition part = parent.addOrReplaceChild(
                clean(data.get("name").getAsString()),
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(off[0], off[1], off[2], rot[0], rot[1], rot[2]));

        if (!node.has("children")) {
            return;
        }
        for (JsonElement child : node.getAsJsonArray("children")) {
            if (child.isJsonObject()) {
                buildGroup(child.getAsJsonObject(), part, pivot, groups, cubes, nodes, uv);
            } else if (child.isJsonPrimitive()) {
                String id = child.getAsString();
                if (groups.containsKey(id)) {
                    JsonObject groupNode = nodes.get(id);
                    if (groupNode != null) {
                        buildGroup(groupNode, part, pivot, groups, cubes, nodes, uv);
                    }
                } else if (cubes.containsKey(id)) {
                    buildCube(cubes.get(id), part, pivot, uv);
                }
            }
        }
    }

    private static void buildCube(JsonObject cube, PartDefinition parent, float[] parentPivot, JsonObject uv) {
        float[] pivot = vec(cube.getAsJsonArray("origin"));
        float[] from = vec(cube.getAsJsonArray("from"));
        float[] to = vec(cube.getAsJsonArray("to"));
        float[] off = offset(pivot, parentPivot);
        float[] rot = rotation(cube.getAsJsonArray("rotation"));
        JsonArray tex = uv.getAsJsonArray(cube.get("uuid").getAsString());
        CubeListBuilder box = CubeListBuilder.create()
                .texOffs(tex.get(0).getAsInt(), tex.get(1).getAsInt())
                .addBox(from[0] - pivot[0], pivot[1] - to[1], from[2] - pivot[2],
                        to[0] - from[0], to[1] - from[1], to[2] - from[2]);
        parent.addOrReplaceChild("cube_" + cube.get("uuid").getAsString().replace("-", ""),
                box,
                PartPose.offsetAndRotation(off[0], off[1], off[2], rot[0], rot[1], rot[2]));
    }

    private static JsonObject read(String path) {
        try (InputStream raw = TripodModel.class.getResourceAsStream(path)) {
            if (raw == null) {
                throw new IllegalStateException("Missing model resource " + path);
            }
            InputStream decoded = path.endsWith(".gz") ? new GZIPInputStream(raw) : raw;
            try (InputStream in = decoded) {
                return JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load model resource " + path, exception);
        }
    }

    private static float[] vec(JsonArray array) {
        return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    private static float[] offset(float[] point, float[] parent) {
        return new float[]{point[0] - parent[0], parent[1] - point[1], point[2] - parent[2]};
    }

    private static float[] rotation(JsonArray array) {
        if (array == null || array.size() < 3) {
            return new float[]{0.0F, 0.0F, 0.0F};
        }
        return new float[]{
                (float) Math.toRadians(-array.get(0).getAsFloat()),
                (float) Math.toRadians(array.get(1).getAsFloat()),
                (float) Math.toRadians(-array.get(2).getAsFloat())
        };
    }

    private static String clean(String name) {
        return name.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static float[] pose(ModelPart part) {
        return new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot};
    }

    private static void reset(ModelPart part, float[] pose) {
        part.x = pose[0];
        part.y = pose[1];
        part.z = pose[2];
        part.xRot = pose[3];
        part.yRot = pose[4];
        part.zRot = pose[5];
    }

    @Override
    public void setupAnim(TripodEntity entity, float limbSwing, float amount, float age,
                          float netHeadYaw, float headPitch) {
        for (int i = 0; i < animated.length; i++) {
            reset(animated[i], rest[i]);
        }

        // This is driven by the entity's synchronized gait phase, not vanilla limbSwing.
        // The tripod therefore visibly walks whenever its own navigation is moving.
        float weight = Mth.clamp(entity.getWalkAmount(), 0.0F, 1.0F);
        float phase = entity.getWalkPhase(age - entity.tickCount);

        Step a = stepAt(phase);
        Step b = stepAt(phase + TWO_PI / 3.0F);
        Step c = stepAt(phase + TWO_PI * 2.0F / 3.0F);

        float groundA = entity.getFootGroundOffset(0);
        float groundB = entity.getFootGroundOffset(1);
        float groundC = entity.getFootGroundOffset(2);

        // Each leg adapts its knee and ankle to the height sampled beneath its foot.
        // This remains active while standing still, so the rig settles onto uneven terrain.
        animateLeg(legA, a, weight, groundA);
        animateLeg(legB, b, weight, groundB);
        animateLeg(legC, c, weight, groundC);

        // Fit a gentle support plane through the three foot samples. The chassis leans
        // into the slope while the head counter-rotates to keep the optic visually steady.
        float slopeX = (groundB - groundA) / 34.0F;
        float slopeZ = ((groundA + groundB) * 0.5F - groundC) / 24.0F;
        float terrainRoll = Mth.clamp((float) Math.atan(slopeX), -0.15F, 0.15F);
        float terrainPitch = Mth.clamp((float) Math.atan(slopeZ), -0.15F, 0.15F);
        body.zRot += terrainRoll;
        body.xRot += terrainPitch;
        head.zRot -= terrainRoll * 0.22F;
        head.xRot -= terrainPitch * 0.22F;

        if (weight > 0.001F) {
            float averageLift = (a.lift() + b.lift() + c.lift()) / 3.0F;
            float averageImpact = (a.impact() + b.impact() + c.impact()) / 3.0F;
            float sway = (float) Math.sin(phase * 0.5F);
            float lateralImpact = a.impact() - b.impact();
            float foreImpact = c.impact() - (a.impact() + b.impact()) * 0.5F;

            // The chassis clears the moving leg, then visibly compresses and rocks
            // when the next foot takes the enormous machine's weight.
            body.y -= averageLift * 0.24F * weight;
            body.y += averageImpact * 0.78F * weight;
            body.zRot += sway * 0.032F * weight + lateralImpact * 0.050F * weight;
            body.xRot += foreImpact * 0.044F * weight;
            head.zRot -= sway * 0.026F * weight;
            head.xRot += (float) Math.sin(phase + 0.45F) * 0.018F * weight;
        }

        // The optic has its own synchronized aim, independent of the walking chassis.
        // This makes it possible to spot a player without first rotating the entire walker.
        head.xRot += entity.getOpticPitch() * ((float) Math.PI / 180.0F);
        head.yRot += entity.getOpticYaw() * ((float) Math.PI / 180.0F);
        head.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.08F;
        head.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.08F;
    }

    private static Step stepAt(float phase) {
        float wrapped = phase % TWO_PI;
        if (wrapped < 0.0F) {
            wrapped += TWO_PI;
        }
        float cycle = wrapped / TWO_PI;

        // A broad, visible stride: long planted phase, then a clearly lifted swing.
        float hipAmplitude = 0.39F;
        float hip;
        float knee;
        float lift = 0.0F;
        float impact = 0.0F;

        if (cycle < STANCE) {
            float t = cycle / STANCE;
            hip = hipAmplitude - 2.0F * hipAmplitude * t;
            knee = 0.025F;
            // The touchdown impulse begins exactly at the stance transition and
            // decays quickly, so the body compresses after the foot meets the ground.
            impact = (float) Math.exp(-t * 15.0F);
        } else {
            float t = (cycle - STANCE) / (1.0F - STANCE);
            float eased = t * t * (3.0F - 2.0F * t);
            hip = -hipAmplitude + 2.0F * hipAmplitude * eased;
            lift = (float) Math.sin(Math.PI * t);
            knee = 0.88F * lift;
            impact = 0.0F;
        }

        float ankle = -hip * 0.48F - knee * 0.72F;
        return new Step(hip, knee, ankle, lift, impact);
    }

    private static void rotateOnAxis(ModelPart part, boolean aroundZ, float angle) {
        if (aroundZ) {
            part.zRot += angle;
        } else {
            part.xRot += angle;
        }
    }

    private static void animateLeg(LegRig leg, Step step, float weight, float groundOffset) {
        float sign = leg.direction;
        ModelPart[] p = leg.chain;

        // Distribute gait motion through the three principal joints.
        rotateOnAxis(p[1], leg.rotateAroundZ, step.hip() * 0.78F * sign * weight);
        rotateOnAxis(p[4], leg.rotateAroundZ,
                (step.knee() + step.hip() * 0.10F) * 0.88F * sign * weight);
        rotateOnAxis(p[6], leg.rotateAroundZ, step.ankle() * 0.72F * sign * weight);

        // Raised terrain shortens the visible leg through the knee; the ankle counter-
        // rotates slightly so the foot does not inherit the full joint angle.
        float terrainFlex = Mth.clamp(groundOffset * 0.055F, -0.22F, 0.22F);
        rotateOnAxis(p[4], leg.rotateAroundZ, terrainFlex * sign);
        rotateOnAxis(p[6], leg.rotateAroundZ, -terrainFlex * 0.58F * sign);
    }

    /** Draw the translucent outer halo around the optic before its bright core. */
    public void renderEyeGlow(PoseStack poseStack, VertexConsumer buffer,
                              int packedLight, int packedOverlay) {
        poseStack.pushPose();
        root.translateAndRotate(poseStack);
        head.translateAndRotate(poseStack);

        float px = eyeLens.x / 16.0F;
        float py = eyeLens.y / 16.0F;
        float pz = eyeLens.z / 16.0F;
        poseStack.translate(px, py, pz);
        poseStack.scale(1.65F, 1.65F, 1.65F);
        poseStack.translate(-px, -py, -pz);
        eyeLens.render(poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
    }

    /** Draw only the optic housing/lens for the full-bright emissive core pass. */
    public void renderEye(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        root.translateAndRotate(poseStack);
        head.translateAndRotate(poseStack);
        eyeLens.render(poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        // Slight cool-steel lift keeps the existing UV texture readable without flattening its shadows.
        root.render(stack, buffer, light, overlay, red * 1.08F, green * 1.09F, blue * 1.10F, alpha);
    }
}
