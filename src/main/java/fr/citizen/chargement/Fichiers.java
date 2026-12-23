package fr.citizen.chargement;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.lwjgl.system.MemoryUtil;

final class Fichiers {
    private static final String RACINE = "/citizenchargement/";

    private Fichiers() {}

    /** Copie une ressource en mémoire native ; à libérer avec memFree. Null si elle n'existe pas. */
    static ByteBuffer natif(String nom) throws IOException {
        byte[] octets;
        try (InputStream flux = Fichiers.class.getResourceAsStream(RACINE + nom)) {
            if (flux == null) return null;
            octets = flux.readAllBytes();
        }
        ByteBuffer tampon = MemoryUtil.memAlloc(octets.length);
        tampon.put(octets).flip();
        return tampon;
    }

    static Properties proprietes(String nom) throws IOException {
        Properties p = new Properties();
        try (InputStream flux = Fichiers.class.getResourceAsStream(RACINE + nom)) {
            if (flux != null) p.load(new InputStreamReader(flux, StandardCharsets.UTF_8));
        }
        return p;
    }
}
