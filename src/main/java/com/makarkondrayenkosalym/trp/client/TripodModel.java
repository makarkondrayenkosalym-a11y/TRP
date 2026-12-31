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

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Renders the supplied Blockbench tripod geometry with a small heavy walking cycle. */
public final class TripodModel extends EntityModel<TripodEntity> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(TRP.MOD_ID, "tripod"), "main");
    private static final String GEO = "/assets/trp/geo/tripod_geometry.json.gz";
    private static final String UV = "/assets/trp/geo/tripod_uv.json";

    private final ModelPart root, body, head, legA, legB, legC, kneeA, kneeB, kneeC, footA, footB, footC;
    private final ModelPart[] animated;
    private final float[][] rest;

    public TripodModel(ModelPart baked) {
        root = baked;
        ModelPart legRoot = root.getChild("bone");
        body = legRoot.getChild("bone5");
        head = root.getChild("head");
        legA = body.getChild("bone10");
        legB = body.getChild("bone25");
        legC = body.getChild("bone6");
        kneeA = legA.getChild("bone15").getChild("bone14").getChild("bone16").getChild("bone17");
        footA = kneeA.getChild("bone18").getChild("bone19");
        kneeB = legB.getChild("bone26").getChild("bone27").getChild("bone28").getChild("bone29").getChild("bone30");
        footB = kneeB.getChild("bone31");
        kneeC = legC.getChild("bone11").getChild("bone20").getChild("bone21").getChild("bone22").getChild("bone23");
        footC = kneeC.getChild("bone24");
        animated = new ModelPart[]{body, head, legA, legB, legC, kneeA, kneeB, kneeC, footA, footB, footC};
        rest = new float[animated.length][];
        for (int i = 0; i < animated.length; i++) rest[i] = pose(animated[i]);
    }

    public static LayerDefinition createBodyLayer() {
        JsonObject model = read(GEO);
        JsonObject uvFile = read(UV);
        Map<String, JsonObject> groups = indexArray(model.getAsJsonArray("groups"));
        Map<String, JsonObject> cubes = indexArray(model.getAsJsonArray("elements"));
        Map<String, JsonObject> nodes = new HashMap<>();
        JsonArray outline = model.getAsJsonArray("outliner");
        for (JsonElement element : outline) indexNode(element, nodes);
        float[] origin = vec(uvFile.getAsJsonArray("entityOrigin"));
        MeshDefinition mesh = new MeshDefinition();
        for (JsonElement element : outline) {
            buildGroup(element.getAsJsonObject(), mesh.getRoot(), origin, groups, cubes, nodes, uvFile.getAsJsonObject("cubes"));
        }
        return LayerDefinition.create(mesh, uvFile.get("textureWidth").getAsInt(), uvFile.get("textureHeight").getAsInt());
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
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        result.put(object.get("uuid").getAsString(), object);
        if (object.has("children")) {
            for (JsonElement child : object.getAsJsonArray("children")) indexNode(child, result);
        }
    }

    private static void buildGroup(JsonObject node, PartDefinition parent, float[] parentPivot,
                                   Map<String, JsonObject> groups, Map<String, JsonObject> cubes,
                                   Map<String, JsonObject> nodes, JsonObject uv) {
        JsonObject data = groups.get(node.get("uuid").getAsString());
        if (data == null) return;
        float[] pivot = vec(data.getAsJsonArray("origin"));
        float[] off = offset(pivot, parentPivot);
        float[] rot = rotation(data.getAsJsonArray("rotation"));
        PartDefinition part = parent.addOrReplaceChild(clean(data.get("name").getAsString()),
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(off[0], off[1], off[2], rot[0], rot[1], rot[2]));
        if (!node.has("children")) return;
        for (JsonElement child : node.getAsJsonArray("children")) {
            if (child.isJsonObject()) {
                buildGroup(child.getAsJsonObject(), part, pivot, groups, cubes, nodes, uv);
            } else if (child.isJsonPrimitive()) {
                String id = child.getAsString();
                if (groups.containsKey(id)) {
                    JsonObject groupNode = nodes.get(id);
                    if (groupNode != null) buildGroup(groupNode, part, pivot, groups, cubes, nodes, uv);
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
        CubeListBuilder box = CubeListBuilder.create().texOffs(tex.get(0).getAsInt(), tex.get(1).getAsInt())
                .addBox(from[0] - pivot[0], pivot[1] - to[1], from[2] - pivot[2],
                        to[0] - from[0], to[1] - from[1], to[2] - from[2]);
        parent.addOrReplaceChild("cube_" + cube.get("uuid").getAsString().replace("-", ""), box,
                PartPose.offsetAndRotation(off[0], off[1], off[2], rot[0], rot[1], rot[2]));
    }

    private static JsonObject read(String path) {
        try (InputStream raw = TripodModel.class.getResourceAsStream(path)) {
            if (raw == null) throw new IllegalStateException("Missing model resource " + path);
            InputStream decoded = path.endsWith(".gz") ? new GZIPInputStream(raw) : raw;
            try (InputStream in = decoded) {
                return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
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
        if (array == null || array.size() < 3) return new float[]{0.0F, 0.0F, 0.0F};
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
        part.x = pose[0]; part.y = pose[1]; part.z = pose[2];
        part.xRot = pose[3]; part.yRot = pose[4]; part.zRot = pose[5];
    }

    @Override
    public void setupAnim(TripodEntity entity, float limbSwing, float amount, float age, float yaw, float pitch) {
        for (int i = 0; i < animated.length; i++) reset(animated[i], rest[i]);
        float weight = Math.min(1.0F, Math.abs(amount) * 2.5F);
        if (weight < 0.015F) return;

        float phase = limbSwing * 0.58F;
        float stepA = (float) Math.sin(phase);
        float stepB = (float) Math.sin(phase + 2.0943951F);
        float stepC = (float) Math.sin(phase + 4.1887902F);
        animateLeg(legA, kneeA, footA, stepA, weight);
        animateLeg(legB, kneeB, footB, stepB, weight);
        animateLeg(legC, kneeC, footC, stepC, weight);

        float impact = Math.max(0.0F, (float) Math.cos(phase * 3.0F));
        float sway = (float) Math.sin(phase * 0.5F);
        body.y += impact * 0.75F * weight;
        body.zRot += sway * 0.025F * weight;
        head.xRot += pitch * ((float) Math.PI / 180.0F) * 0.32F - impact * 0.04F * weight;
        head.yRot += yaw * ((float) Math.PI / 180.0F) * 0.32F + sway * 0.012F * weight;
        head.zRot += sway * 0.022F * weight;
    }

    private static void animateLeg(ModelPart upper, ModelPart knee, ModelPart foot, float stride, float weight) {
        upper.xRot += stride * 0.27F * weight;
        upper.zRot += (float) Math.cos(stride * 2.0F) * 0.025F * weight;
        float lift = Math.max(0.0F, -stride);
        knee.xRot += lift * 0.34F * weight;
        foot.xRot -= lift * 0.10F * weight;
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        root.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
