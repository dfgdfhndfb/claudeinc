import com.example.bubblegun.client.geo.*;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Bakes geo models with the mod's own parser (their layer configs, and an animation at a time if asked) the way
 * GeoRenderer places them on a standing player, and writes the world-space quads, spheres and anchors as JSON
 * for the WebGL preview (preview/armor.html). Development tool for tools/summoner_armor.
 *
 * <p>Args: resourcesDir out.json seconds animationName[,animationName...]|- model[:offsetX] ...
 * (-Dspeed=blocks per second feeds the move animation; -Dpose=spread holds arms and legs apart;
 * -Dhide=prefix,prefix leaves out bones named so, and everything under them).
 */
public final class ArmorDump {
    static final float PX = 1f / 16f;
    static final Map<String, float[]> PARTS = new HashMap<>();
    static {
        // vanilla part pivots (model space, y down) and a gentle showcase pose (pitch, yaw, roll)
        PARTS.put("head", new float[] {0, 0, 0, 0, 0, 0});
        PARTS.put("body", new float[] {0, 0, 0, 0, 0, 0});
        PARTS.put("right_arm", new float[] {-5, 2, 0, 0, 0, 0.08f});
        PARTS.put("left_arm", new float[] {5, 2, 0, 0, 0, -0.08f});
        PARTS.put("right_leg", new float[] {-1.9f, 12, 0, 0, 0, 0.02f});
        PARTS.put("left_leg", new float[] {1.9f, 12, 0, 0, 0, -0.02f});
    }

    static float[] mul(float[] a, float[] b) {
        float[] r = new float[16];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            float s = 0; for (int k = 0; k < 4; k++) s += a[i * 4 + k] * b[k * 4 + j]; r[i * 4 + j] = s;
        }
        return r;
    }
    static float[] ident() { return new float[] {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1}; }
    static float[] trans(float x, float y, float z) { float[] m = ident(); m[3] = x; m[7] = y; m[11] = z; return m; }
    static float[] scale(float x, float y, float z) { float[] m = ident(); m[0] = x; m[5] = y; m[10] = z; return m; }
    static float[] rot(float rx, float ry, float rz) {
        float[] ex = GeoMath.rotate(new float[] {1,0,0}, rx, ry, rz);
        float[] ey = GeoMath.rotate(new float[] {0,1,0}, rx, ry, rz);
        float[] ez = GeoMath.rotate(new float[] {0,0,1}, rx, ry, rz);
        return new float[] {ex[0], ey[0], ez[0], 0, ex[1], ey[1], ez[1], 0, ex[2], ey[2], ez[2], 0, 0,0,0,1};
    }
    static float[] apply(float[] m, float x, float y, float z, float w) {
        return new float[] {m[0]*x+m[1]*y+m[2]*z+m[3]*w, m[4]*x+m[5]*y+m[6]*z+m[7]*w, m[8]*x+m[9]*y+m[10]*z+m[11]*w};
    }

    public static void main(String[] args) throws Exception {
        if ("spread".equals(System.getProperty("pose"))) {
            // Icons: arms and legs held apart so every piece reads as what it is.
            PARTS.get("right_arm")[5] = 0.45f;
            PARTS.get("left_arm")[5] = -0.45f;
            PARTS.get("right_leg")[5] = 0.2f;
            PARTS.get("left_leg")[5] = -0.2f;
        }
        Path res = Path.of(args[0]);
        float time = Float.parseFloat(args[2]);
        String animName = args[3];
        Map<String, GeoAnimation> anims = new HashMap<>();
        Path animDir = res.resolve("assets/bubblegun/animations");
        if (Files.isDirectory(animDir)) {
            try (var s = Files.walk(animDir)) {
                for (Path p : s.toList()) {
                    if (p.toString().endsWith(".animation.json")) {
                        anims.putAll(GeoAnimationParser.parse(p.toString(), Files.newBufferedReader(p),
                                w -> System.err.println("ANIM " + w)));
                    }
                }
            }
        }
        String[] hide = System.getProperty("hide", "").isEmpty() ? new String[0]
                : System.getProperty("hide").split(",");
        JsonArray quads = new JsonArray();
        JsonArray spheres = new JsonArray();
        JsonArray anchors = new JsonArray();
        for (int arg = 4; arg < args.length; arg++) {
            String[] spec = args[arg].split(":");
            String name = spec[0];
            float dx = spec.length > 1 ? Float.parseFloat(spec[1]) : 0f;
            Path geo = res.resolve("assets/bubblegun/geo/" + name + ".geo.json");
            Path layersPath = res.resolve("assets/bubblegun/geo/" + name + ".layers.json");
            GeoLayerConfig config = Files.exists(layersPath)
                    ? GeoLayerConfig.parse(layersPath.toString(),
                            JsonParser.parseReader(Files.newBufferedReader(layersPath)),
                            w -> System.err.println("LAYERS " + w))
                    : GeoLayerConfig.NONE;
            GeoModel model = GeoModelParser.parse(geo.toString(), Files.newBufferedReader(geo), config,
                    w -> System.err.println("GEO " + w));
            GeoPose pose = new GeoPose(model.boneCount());
            if (!animName.equals("-")) {
                AnimationController controller = new AnimationController(model);
                AnimationParameters params = new AnimationParameters();
                params.set(GeoParameter.MOVE_SPEED, Float.parseFloat(System.getProperty("speed", "0")));
                for (String one : animName.split(",")) {
                    GeoAnimation anim = anims.get(one);
                    if (anim == null) { System.err.println("missing animation " + one); continue; }
                    if (one.endsWith(".idle")) {
                        controller.play(anim, 0f);
                    } else {
                        controller.layer(one).play(anim).weight(1f);
                    }
                }
                int ticks = Math.round(time / 0.05f);
                for (int t = 0; t < ticks; t++) controller.tick(0.05f, params);
                controller.pose(0f, params, pose);
            }
            float[][] mats = new float[model.boneCount()][];
            boolean[] hidden = new boolean[model.boneCount()];
            for (int i = 0; i < model.boneCount(); i++) {
                GeoBone bone = model.bone(i);
                hidden[i] = !bone.isRoot() && hidden[bone.parent()];
                for (String prefix : hide) {
                    hidden[i] |= bone.name().startsWith(prefix);
                }
                float[] m;
                if (bone.isRoot()) {
                    float[] part = PARTS.get(bone.name());
                    m = trans(dx, 0, 0);
                    if (part != null) {
                        m = mul(m, trans(part[0] * PX, part[1] * PX, part[2] * PX));
                        m = mul(m, rot(part[3], part[4], part[5]));
                        m = mul(m, trans(pose.positionX(i) * PX, pose.positionY(i) * PX, pose.positionZ(i) * PX));
                    } else {
                        m = mul(m, trans((bone.pivotX() + pose.positionX(i)) * PX,
                                (bone.pivotY() + pose.positionY(i)) * PX, (bone.pivotZ() + pose.positionZ(i)) * PX));
                    }
                } else {
                    GeoBone parent = model.bone(bone.parent());
                    m = mul(mats[bone.parent()], trans((bone.pivotX() - parent.pivotX() + pose.positionX(i)) * PX,
                            (bone.pivotY() - parent.pivotY() + pose.positionY(i)) * PX,
                            (bone.pivotZ() - parent.pivotZ() + pose.positionZ(i)) * PX));
                }
                m = mul(m, rot(bone.rotX() + pose.rotationX(i), bone.rotY() + pose.rotationY(i),
                        bone.rotZ() + pose.rotationZ(i)));
                m = mul(m, scale(pose.scaleX(i), pose.scaleY(i), pose.scaleZ(i)));
                mats[i] = m;
                if (!pose.visible(i) || hidden[i]) {
                    continue;
                }
                float[] origin = apply(m, 0, 0, 0, 1);
                if (bone.name().endsWith("anchor") || bone.name().startsWith("anchor")) {
                    JsonObject a = new JsonObject(); a.addProperty("name", bone.name());
                    a.add("p", arr(-origin[0], 1.5f - origin[1], origin[2])); anchors.add(a);
                }
                if (bone.sphere() != null) {
                    float sc = (float) Math.sqrt(m[0]*m[0] + m[4]*m[4] + m[8]*m[8]);
                    JsonObject s = new JsonObject();
                    s.add("c", arr(-origin[0], 1.5f - origin[1], origin[2]));
                    s.addProperty("r", bone.sphere().radius() * PX * sc);
                    s.addProperty("tint", Integer.toUnsignedString(bone.sphere().tint()));
                    s.addProperty("film", bone.sphere().film());
                    spheres.add(s);
                    continue;
                }
                for (GeoQuad q : bone.quads()) {
                    JsonObject o = new JsonObject();
                    o.addProperty("layer", bone.layer().name());
                    JsonArray pos = new JsonArray();
                    JsonArray uv = new JsonArray();
                    JsonArray nrm = new JsonArray();
                    JsonArray phase = new JsonArray();
                    float[] fn = apply(m, q.normalX(), q.normalY(), q.normalZ(), 0);
                    for (int c = 0; c < 4; c++) {
                        float x = q.position(c, 0), y = q.position(c, 1), z = q.position(c, 2);
                        float[] p = apply(m, x * PX, y * PX, z * PX, 1);
                        pos.add(-p[0]); pos.add(1.5f - p[1]); pos.add(p[2]);
                        uv.add(q.u(c)); uv.add(q.v(c));
                        float[] n = fn;
                        if (bone.radialNormals() && x * x + y * y + z * z > 1e-8f) {
                            n = apply(m, x, y, z, 0);
                        }
                        float len = (float) Math.sqrt(n[0]*n[0]+n[1]*n[1]+n[2]*n[2]);
                        nrm.add(-n[0]/len); nrm.add(-n[1]/len); nrm.add(n[2]/len);
                        phase.add(Math.max(0, Math.round(4096 - (bone.pivotY() + y) * 4f)));
                    }
                    o.add("p", pos); o.add("uv", uv); o.add("n", nrm); o.add("ph", phase);
                    o.addProperty("tex", name);
                    quads.add(o);
                }
            }
        }
        JsonObject out = new JsonObject();
        out.add("quads", quads); out.add("spheres", spheres); out.add("anchors", anchors);
        Files.writeString(Path.of(args[1]), out.toString());
        System.err.println("quads " + quads.size() + " spheres " + spheres.size());
    }

    static JsonArray arr(float... v) { JsonArray a = new JsonArray(); for (float f : v) a.add(f); return a; }
}
