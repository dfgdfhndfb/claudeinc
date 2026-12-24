import com.example.bubblegun.client.geo.GeoLayerConfig;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoModelParser;
import com.example.bubblegun.client.ranger.logic.ArmReach;
import com.example.bubblegun.client.ranger.logic.ArmRig;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Rotation;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.client.ranger.logic.WeaponShape;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Places a ranger weapon and the player's arms in first person exactly as the game does ({@link WeaponShape},
 * {@link WeaponPoseSolver} and {@link ArmRig}, at rest: no breathing, walking, sway or recoil), for the first person
 * preview. Development tool for tools/ranger_weapons.
 *
 * <p>Arguments: {@code resourcesDir weaponId aim gripLeft}: the off hand's grip as {@code x,y,z} in weapon space
 * blocks where the model draws it (a bow's string moves as it is drawn), or {@code -} for its rest place. Prints
 * one JSON object: the weapon's placement (view space translation, rotation quaternion, scale) and each drawn arm
 * (whether it is the right one, its shoulder pivot, rotation, and scale across and along it).
 */
public final class FirstPersonPose {

    private FirstPersonPose() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            throw new IllegalArgumentException("usage: FirstPersonPose resourcesDir weaponId aim gripLeft");
        }
        String id = args[1];
        HoldStyle style = HoldStyle.of(RangerRoster.find(id).orElseThrow(
                () -> new IllegalArgumentException("no such weapon: " + id)).category());
        WeaponShape shape = WeaponShape.of(load(Path.of(args[0]), id));
        float aim = Float.parseFloat(args[2]);
        Vec3 drawnLeft = point(args[3]);
        WeaponPoseSolver.Input input = new WeaponPoseSolver.Input(style, shape.sight(style), shape.center(), false,
                aim, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, RecoilSprings.Offset.NONE, -1.0f);
        Placement placement = WeaponPoseSolver.solve(input);
        Vec3 gripLeft = drawnLeft != null ? drawnLeft : shape.gripLeft();
        Vec3 offGrip = gripLeft == null || shape.gripLeft() == null ? null : placement.apply(gripLeft);
        float offAmount = style.offHand().amount(aim);
        ArmRig.Arms arms = ArmRig.place(false, placement.apply(Vec3.ZERO), offGrip, offAmount);

        StringBuilder out = new StringBuilder("{\"placement\":{\"t\":").append(vector(placement.translation()))
                .append(",\"q\":").append(quaternion(placement.rotation()))
                .append(",\"s\":").append(number(placement.scale())).append("},\"arms\":[")
                .append(arm(arms.main(), arms.mainRight()));
        if (arms.off() != null) {
            out.append(',').append(arm(arms.off(), !arms.mainRight()));
        }
        System.out.println(out.append("]}"));
    }

    private static GeoModel load(Path resources, String id) throws IOException {
        Path geo = resources.resolve("assets/bubblegun/geo/ranger/" + id + ".geo.json");
        Path layers = resources.resolve("assets/bubblegun/geo/ranger/" + id + ".layers.json");
        GeoLayerConfig config = GeoLayerConfig.NONE;
        if (Files.exists(layers)) {
            try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
                config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader),
                        warning -> System.err.println("WARN layers " + warning));
            }
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config,
                    warning -> System.err.println("WARN geo " + warning));
        }
    }

    private static Vec3 point(String text) {
        if (text.equals("-")) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length != 3) {
            throw new IllegalArgumentException("a point is x,y,z: " + text);
        }
        return new Vec3(Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
    }

    private static String arm(ArmReach.Arm arm, boolean right) {
        return "{\"right\":" + right + ",\"origin\":" + vector(arm.origin()) + ",\"q\":"
                + quaternion(arm.rotation()) + ",\"width\":" + number(arm.width()) + ",\"length\":"
                + number(arm.length()) + "}";
    }

    private static String vector(Vec3 vector) {
        return "[" + number(vector.x()) + "," + number(vector.y()) + "," + number(vector.z()) + "]";
    }

    private static String quaternion(Rotation rotation) {
        return "[" + number(rotation.x()) + "," + number(rotation.y()) + "," + number(rotation.z()) + ","
                + number(rotation.w()) + "]";
    }

    private static String number(float value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
