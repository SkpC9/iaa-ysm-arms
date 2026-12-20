package com.dsh.iaaysmarms;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Geometry-based fallback for open YSM model packs. It reads the model's own
 * arm.json and computes the bounds of the cubes that belong to LeftArm and
 * RightArm (following each bone's parent chain, because child bones such as
 * "bone2" or "LeftHandLocator3" do not always carry a side prefix).
 *
 * <p>This handles hand-authored packs whose bone pivots are deliberately far
 * outside the visible arm cubes. Encrypted .ysm archives are not readable as
 * zip/json; those use the native-vertex measurement first and the pivot
 * heuristic last.
 */
final class YsmModelGeometry {
    private static final System.Logger LOGGER = System.getLogger("IAA-YSM-Arms");
    private static boolean loggedReadFailure;

    private YsmModelGeometry() {
    }

    static ArmPlacement.CenterPair fromCurrentModel(String modelId) {
        if (modelId == null || modelId.isBlank()) {
            return null;
        }
        try {
            Path root = FMLPaths.CONFIGDIR.get().resolve("yes_steve_model");
            return fromModelRoot(root, modelId);
        } catch (Throwable failure) {
            if (!loggedReadFailure) {
                loggedReadFailure = true;
                LOGGER.log(System.Logger.Level.WARNING,
                        "[IAA-YSM-Arms] Could not read model arm.json geometry; using measured/pivot fallback.", failure);
            }
            return null;
        }
    }

    /** Testable filesystem entry; root is the config/yes_steve_model directory. */
    static ArmPlacement.CenterPair fromModelRoot(Path root, String modelId) {
        if (root == null || modelId == null || modelId.isBlank()) {
            return null;
        }
        try {
            String normalizedId = normalizeModelId(modelId);
            ArmPlacement.CenterPair result = fromDirectoryTree(
                    root.resolve("builtin"), root.resolve("builtin"), modelId, normalizedId);
            if (result != null) {
                return result;
            }
            result = fromDirectoryTree(root.resolve("custom"), root.resolve("custom"), modelId, normalizedId);
            if (result != null) {
                return result;
            }
            return fromZipPacks(root.resolve("custom"), modelId, normalizedId);
        } catch (Throwable failure) {
            if (!loggedReadFailure) {
                loggedReadFailure = true;
                LOGGER.log(System.Logger.Level.WARNING,
                        "[IAA-YSM-Arms] Could not read model arm.json geometry; using measured/pivot fallback.", failure);
            }
            return null;
        }
    }

    /** Parses one arm.json stream and returns raw cube bounds in model pixels. */
    static ArmPlacement.CenterPair parseArmBounds(InputStream input) {
        try {
            JsonElement parsed = JsonParser.parseReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return null;
            }
            JsonElement geometries = parsed.getAsJsonObject().get("minecraft:geometry");
            if (geometries == null) {
                return null;
            }
            List<JsonElement> geometryList = new ArrayList<>();
            if (geometries.isJsonArray()) {
                geometries.getAsJsonArray().forEach(geometryList::add);
            } else if (geometries.isJsonObject()) {
                geometryList.add(geometries);
            } else {
                return null;
            }

            for (JsonElement geometryElement : geometryList) {
                if (!geometryElement.isJsonObject()) {
                    continue;
                }
                JsonElement bonesElement = geometryElement.getAsJsonObject().get("bones");
                if (bonesElement == null || !bonesElement.isJsonArray()) {
                    continue;
                }
                JsonArray bones = bonesElement.getAsJsonArray();
                Map<String, String> parents = new HashMap<>();
                for (JsonElement boneElement : bones) {
                    if (!boneElement.isJsonObject()) {
                        continue;
                    }
                    JsonObject bone = boneElement.getAsJsonObject();
                    String name = stringField(bone, "name");
                    if (name != null) {
                        parents.put(name, stringField(bone, "parent"));
                    }
                }
                double[][] bounds = {newBounds(), newBounds()};
                List<List<double[]>> sideCubes = List.of(new ArrayList<>(), new ArrayList<>());
                Map<String, JsonObject> boneObjects = new HashMap<>();
                for (JsonElement boneElement : bones) {
                    if (boneElement.isJsonObject()) {
                        JsonObject bone = boneElement.getAsJsonObject();
                        String name = stringField(bone, "name");
                        if (name != null) {
                            boneObjects.put(name, bone);
                        }
                    }
                }
                boolean armChainRotated = false;
                for (JsonElement boneElement : bones) {
                    if (!boneElement.isJsonObject()) {
                        continue;
                    }
                    JsonObject bone = boneElement.getAsJsonObject();
                    String name = stringField(bone, "name");
                    if (name == null) {
                        continue;
                    }
                    int side = sideOf(name, parents);
                    if (side < 0 || side > 1) {
                        continue;
                    }
                    // Keep the actual left/right arm chain. Decorative children
                    // such as gears, shoulder pads, tails or sleeves are parented
                    // to LeftArm/RightArm but must not pull the grip centre away.
                    String sidePrefix = side == 0 ? "Left" : "Right";
                    if (!name.startsWith(sidePrefix)) {
                        continue;
                    }
                    // Raw cube bounds ignore bone rotations. If a core bone (or
                    // an ancestor such as the shoulder) is rotated, let the
                    // actual native vertex measurement handle this model.
                    if (hasRotationInChain(name, boneObjects)) {
                        armChainRotated = true;
                    }
                    JsonElement cubesElement = bone.get("cubes");
                    if (cubesElement == null || !cubesElement.isJsonArray()) {
                        continue;
                    }
                    for (JsonElement cubeElement : cubesElement.getAsJsonArray()) {
                        if (!cubeElement.isJsonObject()) {
                            continue;
                        }
                        JsonObject cube = cubeElement.getAsJsonObject();
                        float[] origin = floatArray(cube.get("origin"), 3);
                        float[] size = floatArray(cube.get("size"), 3);
                        if (origin == null || size == null) {
                            continue;
                        }
                        double x1 = origin[0];
                        double x2 = origin[0] + size[0];
                        double y1 = origin[1];
                        double y2 = origin[1] + size[1];
                        double z1 = origin[2];
                        double z2 = origin[2] + size[2];
                        extend(bounds[side], x1, x2, y1, y2, z1, z2);
                        sideCubes.get(side).add(new double[]{x1, x2, y1, y2, z1, z2});
                    }
                }
                boolean hasLeft = bounds[0][0] != Double.POSITIVE_INFINITY;
                boolean hasRight = bounds[1][0] != Double.POSITIVE_INFINITY;
                if (hasLeft || hasRight) {
                    if (armChainRotated) {
                        return null;
                    }
                    ArmPlacement.Center left = hasLeft ? armCenter(bounds[0], sideCubes.get(0)) : null;
                    ArmPlacement.Center right = hasRight ? armCenter(bounds[1], sideCubes.get(1)) : null;
                    return new ArmPlacement.CenterPair(left, right);
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static ArmPlacement.CenterPair fromDirectoryTree(
            Path directory, Path base, String modelId, String normalizedId) throws IOException {
        if (!Files.isDirectory(directory)) {
            return null;
        }
        List<Path> descriptors = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(directory, 7)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> "ysm.json".equals(path.getFileName().toString()))
                    .forEach(descriptors::add);
        }
        for (Path descriptor : descriptors) {
            Path modelDirectory = descriptor.getParent();
            String relative = base.relativize(modelDirectory).toString().replace('\\', '/');
            String folderName = modelDirectory.getFileName().toString();
            boolean idMatch = relative.equals(modelId) || relative.endsWith("/" + modelId)
                    || relative.equals(normalizedId) || relative.endsWith("/" + normalizedId)
                    || folderName.equals(modelId) || folderName.equals(normalizedId);
            JsonObject root = readJson(descriptor);
            if (root == null) {
                continue;
            }
            if (!idMatch) {
                JsonObject metadata = objectField(root, "metadata");
                String displayName = metadata == null ? null : stringField(metadata, "name");
                idMatch = modelId.equals(displayName);
            }
            if (!idMatch) {
                continue;
            }
            Path armPath = resolveArmPath(modelDirectory, root);
            if (armPath != null && Files.isRegularFile(armPath)) {
                try (InputStream input = Files.newInputStream(armPath)) {
                    ArmPlacement.CenterPair bounds = parseArmBounds(input);
                    if (bounds != null) {
                        return bounds;
                    }
                }
            }
        }
        // Older/minimal packs can contain arm.json without a ysm.json
        // descriptor. Scan those directly using the directory name as the ID.
        List<Path> armFiles = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(directory, 7)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> "arm.json".equals(path.getFileName().toString()))
                    .forEach(armFiles::add);
        }
        for (Path armPath : armFiles) {
            Path parent = armPath.getParent();
            Path modelDirectory = parent != null && "models".equals(parent.getFileName().toString())
                    ? parent.getParent() : parent;
            if (modelDirectory == null) {
                continue;
            }
            String relative = base.relativize(modelDirectory).toString().replace('\\', '/');
            String folderName = modelDirectory.getFileName().toString();
            boolean idMatch = relative.equals(modelId) || relative.endsWith("/" + modelId)
                    || relative.equals(normalizedId) || relative.endsWith("/" + normalizedId)
                    || folderName.equals(modelId) || folderName.equals(normalizedId);
            if (!idMatch) {
                continue;
            }
            try (InputStream input = Files.newInputStream(armPath)) {
                ArmPlacement.CenterPair bounds = parseArmBounds(input);
                if (bounds != null) {
                    return bounds;
                }
            }
        }
        return null;
    }

    private static ArmPlacement.CenterPair fromZipPacks(
            Path customDirectory, String modelId, String normalizedId) throws IOException {
        if (!Files.isDirectory(customDirectory)) {
            return null;
        }
        try (DirectoryStream<Path> archives = Files.newDirectoryStream(customDirectory, "*.zip")) {
            for (Path archive : archives) {
                String archiveId = archive.getFileName().toString();
                int dot = archiveId.lastIndexOf('.');
                if (dot > 0) {
                    archiveId = archiveId.substring(0, dot);
                }
                try (ZipFile zip = new ZipFile(archive.toFile())) {
                    var entries = zip.entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry descriptorEntry = entries.nextElement();
                        String entryName = descriptorEntry.getName().replace('\\', '/');
                        if (descriptorEntry.isDirectory() || !entryName.endsWith("ysm.json")) {
                            continue;
                        }
                        String prefix = entryName.equals("ysm.json")
                                ? ""
                                : entryName.substring(0, entryName.length() - "ysm.json".length());
                        String rootName = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
                        int slash = rootName.lastIndexOf('/');
                        String leafName = slash >= 0 ? rootName.substring(slash + 1) : rootName;
                        boolean idMatch = rootName.equals(modelId) || modelId.endsWith("/" + rootName)
                                || leafName.equals(modelId) || modelId.endsWith("/" + leafName)
                                || archiveId.equals(modelId) || modelId.endsWith("/" + archiveId)
                                || rootName.equals(normalizedId) || normalizedId.endsWith("/" + rootName)
                                || leafName.equals(normalizedId) || normalizedId.endsWith("/" + leafName)
                                || archiveId.equals(normalizedId) || normalizedId.endsWith("/" + archiveId);
                        JsonObject root = null;
                        try (InputStream input = zip.getInputStream(descriptorEntry)) {
                            root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                        } catch (Throwable ignored) {
                            continue;
                        }
                        if (!idMatch) {
                            JsonObject metadata = objectField(root, "metadata");
                            idMatch = metadata != null && modelId.equals(stringField(metadata, "name"));
                        }
                        if (!idMatch) {
                            continue;
                        }
                        String armRelative = armRelativeFrom(root);
                        String armEntryName = prefix + armRelative;
                        ZipEntry armEntry = zip.getEntry(armEntryName);
                        if (armEntry == null) {
                            armEntry = zip.getEntry(armEntryName.replace('/', '\\'));
                        }
                        if (armEntry != null) {
                            try (InputStream input = zip.getInputStream(armEntry)) {
                                ArmPlacement.CenterPair bounds = parseArmBounds(input);
                                if (bounds != null) {
                                    return bounds;
                                }
                            }
                        }
                    }
                    ArmPlacement.CenterPair legacyBounds = legacyZipArmBounds(zip, archiveId, modelId, normalizedId);
                    if (legacyBounds != null) {
                        return legacyBounds;
                    }
                } catch (IOException ignored) {
                    // Not a readable zip (possibly a binary .ysm or an unrelated archive).
                }
            }
        }
        return null;
    }

    /** arm.json at the model root without a ysm.json descriptor (older packs). */
    private static ArmPlacement.CenterPair legacyZipArmBounds(
            ZipFile zip, String archiveId, String modelId, String normalizedId) throws IOException {
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String path = entry.getName().replace('\\', '/');
            if (entry.isDirectory() || !path.endsWith("/arm.json")) {
                continue;
            }
            String prefix = path.substring(0, path.length() - "arm.json".length());
            String rootName = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
            if (rootName.endsWith("/models")) {
                rootName = rootName.substring(0, rootName.length() - "/models".length());
            }
            int slash = rootName.lastIndexOf('/');
            String leafName = slash >= 0 ? rootName.substring(slash + 1) : rootName;
            boolean idMatch = rootName.equals(modelId) || modelId.endsWith("/" + rootName)
                    || leafName.equals(modelId) || modelId.endsWith("/" + leafName)
                    || archiveId.equals(modelId) || modelId.endsWith("/" + archiveId)
                    || rootName.equals(normalizedId) || normalizedId.endsWith("/" + rootName)
                    || leafName.equals(normalizedId) || normalizedId.endsWith("/" + leafName)
                    || archiveId.equals(normalizedId) || normalizedId.endsWith("/" + archiveId);
            if (!idMatch) {
                continue;
            }
            try (InputStream input = zip.getInputStream(entry)) {
                ArmPlacement.CenterPair bounds = parseArmBounds(input);
                if (bounds != null) {
                    return bounds;
                }
            }
        }
        return null;
    }

    private static Path resolveArmPath(Path modelDirectory, JsonObject root) {
        String relative = armRelativeFrom(root);
        Path resolved = modelDirectory.resolve(relative).normalize();
        return resolved.startsWith(modelDirectory) ? resolved : null;
    }

    private static String armRelativeFrom(JsonObject root) {
        JsonObject files = objectField(root, "files");
        JsonObject player = files == null ? null : objectField(files, "player");
        JsonObject model = player == null ? null : objectField(player, "model");
        String relative = model == null ? null : stringField(model, "arm");
        return relative == null || relative.isBlank() ? "models/arm.json" : relative;
    }

    private static JsonObject readJson(Path path) {
        try (InputStream input = Files.newInputStream(path)) {
            JsonElement element = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int sideOf(String name, Map<String, String> parents) {
        String current = name;
        for (int depth = 0; depth < 32 && current != null; depth++) {
            if ("LeftArm".equals(current)) {
                return 0;
            }
            if ("RightArm".equals(current)) {
                return 1;
            }
            current = parents.get(current);
        }
        // Some arm-only submodels omit parent links on locators. Names in YSM
        // packs still use Left*/Right* in that case.
        if (name.startsWith("Left")) {
            return 0;
        }
        if (name.startsWith("Right")) {
            return 1;
        }
        return -1;
    }

    private static String normalizeModelId(String modelId) {
        String normalized = modelId;
        String lower = normalized.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".zip")) {
            normalized = normalized.substring(0, normalized.length() - 4);
        } else if (lower.endsWith(".ysm")) {
            normalized = normalized.substring(0, normalized.length() - 4);
        }
        return normalized;
    }

    private static void extend(double[] b, double x1, double x2, double y1, double y2, double z1, double z2) {
        b[0] = Math.min(b[0], Math.min(x1, x2));
        b[1] = Math.max(b[1], Math.max(x1, x2));
        b[2] = Math.min(b[2], Math.min(y1, y2));
        b[3] = Math.max(b[3], Math.max(y1, y2));
        b[4] = Math.min(b[4], Math.min(z1, z2));
        b[5] = Math.max(b[5], Math.max(z1, z2));
    }

    private static double[] newBounds() {
        return new double[]{
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY
        };
    }

    /**
     * Y stays centred on the complete core arm (vertical fit is stable).
     * YSM's HandLocator and hand geometry sit at LOW Y; the high-Y end is the
     * shoulder. X/Z use the cubes that reach the hand end (within 2 pixels of
     * min Y): that is the region which actually grips the gun and it is not
     * dragged sideways by a cuff, sleeve flare, gear or mid-arm decoration.
     */
    private static ArmPlacement.Center armCenter(double[] all, List<double[]> cubes) {
        double[] hand = newBounds();
        double handThreshold = all[2] + 2.0D;
        for (double[] cube : cubes) {
            if (cube[2] <= handThreshold) {
                extend(hand, cube[0], cube[1], cube[2], cube[3], cube[4], cube[5]);
            }
        }
        if (hand[0] == Double.POSITIVE_INFINITY) {
            hand = all;
        }
        return new ArmPlacement.Center(
                // YSM's Bedrock->Minecraft geometry loader mirrors X: every
                // bone pivot and cube X is negated relative to arm.json. Our
                // renderer works in that native model space, so flip the X
                // centre read from JSON as well. Without this, both arms shift
                // left by about 2 * centreX / 16 (larger wide-model bias).
                -(float) ((hand[0] + hand[1]) * 0.5D),
                (float) ((all[2] + all[3]) * 0.5D),
                (float) ((hand[4] + hand[5]) * 0.5D)
        );
    }

    private static JsonObject objectField(JsonObject object, String name) {
        JsonElement element = object.get(name);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static boolean hasRotationInChain(String name, Map<String, JsonObject> boneObjects) {
        String current = name;
        for (int depth = 0; depth < 32 && current != null; depth++) {
            JsonObject bone = boneObjects.get(current);
            if (bone == null) {
                return false;
            }
            JsonElement rotation = bone.get("rotation");
            if (rotation != null && rotation.isJsonArray()) {
                for (JsonElement angle : rotation.getAsJsonArray()) {
                    if (angle.isJsonPrimitive() && Math.abs(angle.getAsDouble()) > 1.0e-6D) {
                        return true;
                    }
                }
            }
            current = stringField(bone, "parent");
        }
        return false;
    }

    private static String stringField(JsonObject object, String name) {
        JsonElement element = object.get(name);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static float[] floatArray(JsonElement element, int expected) {
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() < expected) {
            return null;
        }
        try {
            float[] result = new float[expected];
            for (int i = 0; i < expected; i++) {
                result[i] = array.get(i).getAsFloat();
            }
            return result;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
