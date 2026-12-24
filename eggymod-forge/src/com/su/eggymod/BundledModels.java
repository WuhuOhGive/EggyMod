package com.su.eggymod;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Installs the player models shipped inside this jar (mgd / su00 / su01 / su02) into
 * {@code <game dir>/3d-skin/EntityPlayer/<model>}.
 *
 * <p>MMD Skin only ever loads models from disk, so the models are packed as jar resources
 * ({@code assets/eggymod/models/...}, written by {@code build.py} together with an
 * {@code index.txt} and a content stamp) and unpacked here at the very start of client init,
 * before the bundled MMD Skin initializer scans that folder. A single egg-mod jar is then
 * enough for the whole feature set - no separately installed models, and no first-run
 * {@code 3d-skin.zip} download either.</p>
 *
 * <p>Forge build: game dir comes from FMLPaths, everything else is identical to the Fabric one.</p>
 *
 * <p>Every extracted model folder carries a {@code .eggymod_bundled} marker holding the bundle
 * stamp. When the marker already matches, the folder is left alone: restarts are cheap and
 * local tweaks to a bundled model survive, while a new build (new stamp) refreshes the bundled
 * files. This class deliberately touches no game or loader classes directly so it can be
 * tested outside Minecraft ({@link #installTo(File)}).</p>
 */
public final class BundledModels {

    /** Folder inside the jar that holds index.txt and the per-model trees. */
    static final String RESOURCE_ROOT = "assets/eggymod/models/";
    static final String INDEX = RESOURCE_ROOT + "index.txt";
    static final String INDEX_PREFIX = "#eggymod-bundled-models 1 ";
    /** Marker file inside each model folder; its content is the bundle stamp. */
    static final String MARKER = ".eggymod_bundled";
    /** Marker written by releases before the rename; migrated in place. */
    static final String LEGACY_MARKER = ".eggmod_bundled";

    private BundledModels() {
    }

    /** Unpacks/updates the bundled models in the running game's directory. Never throws. */
    public static String install() {
        try {
            return installTo(gameDir());
        } catch (Throwable t) {
            return "failed: " + t;
        }
    }

    /** Game directory as Forge sees it (FMLPaths.GAMEDIR); falls back to the working directory. */
    static File gameDir() {
        try {
            Class<?> pathsType = Class.forName("net.minecraftforge.fml.loading.FMLPaths");
            Object gameDir = pathsType.getField("GAMEDIR").get(null);
            Object path = gameDir.getClass().getMethod("get").invoke(gameDir);
            Object file = path.getClass().getMethod("toFile").invoke(path);
            if (file instanceof File && ((File) file).isDirectory()) {
                return (File) file;
            }
        } catch (Throwable ignored) {
        }
        return new File(".");
    }

    /**
     * Syncs every model listed in {@code index.txt} into {@code <gameDir>/3d-skin/EntityPlayer}.
     * Returns a one-line summary for the startup log.
     */
    static String installTo(File gameDir) throws IOException {
        List<String> lines = readLines(openResource(INDEX));
        if (lines.isEmpty()) {
            return "none packed";
        }
        String header = lines.get(0);
        if (!header.startsWith(INDEX_PREFIX)) {
            return "bad index header: " + header;
        }
        String stamp = header.substring(INDEX_PREFIX.length()).trim();

        Map<String, List<String>> models = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            String entry = line.trim();
            if (entry.isEmpty() || entry.startsWith("#")) {
                continue;
            }
            int slash = entry.indexOf('/');
            if (slash <= 0 || slash == entry.length() - 1) {
                continue;
            }
            String model = entry.substring(0, slash);
            String rel = entry.substring(slash + 1);
            if (!safe(model) || !safe(rel)) {
                continue;
            }
            List<String> files = models.get(model);
            if (files == null) {
                files = new ArrayList<>();
                models.put(model, files);
            }
            files.add(rel);
        }
        if (models.isEmpty()) {
            return "none packed";
        }

        File playerDir = new File(new File(gameDir, "3d-skin"), "EntityPlayer");
        int extracted = 0;
        int current = 0;
        int writtenFiles = 0;
        List<String> failures = new ArrayList<>();
        for (Map.Entry<String, List<String>> model : models.entrySet()) {
            String name = model.getKey();
            File dir = new File(playerDir, name);
            File marker = new File(dir, MARKER);
            File legacyMarker = new File(dir, LEGACY_MARKER);
            if (!marker.isFile() && legacyMarker.isFile()) {
                try {
                    Files.move(legacyMarker.toPath(), marker.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (Throwable ignored) {
                }
            }
            if (marker.isFile() && stamp.equals(readMarker(marker))) {
                current++;
                continue;
            }
            try {
                int count = 0;
                for (String rel : model.getValue()) {
                    String resource = RESOURCE_ROOT + name + "/" + rel;
                    InputStream in = openResource(resource);
                    if (in == null) {
                        throw new IOException("missing jar resource " + resource);
                    }
                    try {
                        File target = new File(dir, rel.replace('/', File.separatorChar));
                        File parent = target.getParentFile();
                        if (parent != null && !parent.isDirectory() && !parent.mkdirs()
                                && !parent.isDirectory()) {
                            throw new IOException("cannot create " + parent);
                        }
                        Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        in.close();
                    }
                    count++;
                }
                Files.write(marker.toPath(), (stamp + "\n").getBytes(StandardCharsets.UTF_8));
                extracted++;
                writtenFiles += count;
            } catch (Throwable t) {
                failures.add(name + ": " + t);
            }
        }

        StringBuilder out = new StringBuilder();
        out.append(models.size()).append(" bundled (");
        boolean first = true;
        for (String name : models.keySet()) {
            if (!first) {
                out.append(", ");
            }
            out.append(name);
            first = false;
        }
        out.append("): extracted ").append(extracted).append(" (").append(writtenFiles)
                .append(" files), up to date ").append(current);
        if (!failures.isEmpty()) {
            out.append(", FAILED ").append(failures);
        }
        return out.toString();
    }

    /** Rejects absolute paths and parent hops so a bad index can never write outside the folder. */
    private static boolean safe(String path) {
        if (path.indexOf(':') >= 0 || path.startsWith("/") || path.startsWith("\\")) {
            return false;
        }
        for (String part : path.replace('\\', '/').split("/")) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                return false;
            }
        }
        return true;
    }

    private static InputStream openResource(String name) {
        InputStream in = BundledModels.class.getClassLoader().getResourceAsStream(name);
        if (in == null) {
            in = BundledModels.class.getResourceAsStream("/" + name);
        }
        return in;
    }

    private static List<String> readLines(InputStream in) throws IOException {
        List<String> lines = new ArrayList<>();
        if (in == null) {
            return lines;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static String readMarker(File marker) {
        try {
            return new String(Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8).trim();
        } catch (Throwable t) {
            return "";
        }
    }
}
