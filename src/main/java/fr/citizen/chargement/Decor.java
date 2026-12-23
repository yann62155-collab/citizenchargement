package fr.citizen.chargement;

import static org.lwjgl.opengl.GL32C.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Properties;
import net.neoforged.fml.earlydisplay.ElementShader;
import net.neoforged.fml.earlydisplay.QuadHelper;
import net.neoforged.fml.earlydisplay.RenderElement;
import net.neoforged.fml.earlydisplay.SimpleBufferBuilder;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

/** Dessine la vidéo, le titre et la barre de progression. */
final class Decor {
    // Unités de texture que Minecraft n'utilise pas.
    private static final int UNITE_VIDEO = 13;
    private static final int UNITE_TITRE = 14;

    private static final int BLANC = 0xFFFFFFFF;
    private static final int OR = couleur(214, 172, 74, 255);
    private static final int OR_CLAIR = couleur(255, 226, 140, 255);
    private static final int NUIT = couleur(9, 14, 28, 215);
    private static final int OMBRE = couleur(0, 0, 0, 190);
    private static final int TRANSPARENT = couleur(0, 0, 0, 0);

    private final Video video;
    private final Son son;
    private final Progression progression = new Progression();
    private final boolean avecBarre;
    private final boolean avecTitre;
    private final SimpleBufferBuilder tampon = new SimpleBufferBuilder(1024);
    private final int[] tailleTitre = new int[2];

    private int textureVideo;
    private int textureTitre;
    private int videoL;
    private int videoH;

    Decor() throws IOException {
        Properties p = Fichiers.proprietes("reglages.properties");
        Properties v = Fichiers.proprietes("video.properties");
        avecBarre = Boolean.parseBoolean(p.getProperty("barre", "true"));
        video = new Video(Double.parseDouble(v.getProperty("ips", "24")));
        son = new Son(Float.parseFloat(p.getProperty("volume", "60")) / 100f);
        textureVideo = creerTexture(UNITE_VIDEO);
        boolean titre = Boolean.parseBoolean(p.getProperty("titre", "true"));
        avecTitre = titre && chargerTitre();
        glActiveTexture(GL_TEXTURE0);
    }

    int nombreImages() {
        return video.nombreImages();
    }

    void demarrer() {
        video.demarrer();
        son.demarrer();
    }

    void dessiner(RenderElement.DisplayContext ctx) {
        int uniteAvant = glGetInteger(GL_ACTIVE_TEXTURE);
        ElementShader shader = ctx.elementShader();
        float l = ctx.scaledWidth();
        float h = ctx.scaledHeight();

        envoyerImage();
        if (videoL > 0) dessinerVideo(shader, l, h);
        if (avecBarre || avecTitre) {
            shader.updateRenderTypeUniform(ElementShader.RenderType.BAR);
            tampon.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
            degrade(h * 0.70f, h, l);
            if (avecBarre) dessinerBarre(l, h);
            tampon.draw();
        }
        if (avecTitre) dessinerTitre(shader, l, h);

        glActiveTexture(uniteAvant);
    }

    private void dessinerVideo(ElementShader shader, float l, float h) {
        // Remplit toute la fenêtre en rognant ce qui dépasse.
        float ecran = l / h;
        float image = videoL / (float) videoH;
        float u = image > ecran ? (1f - ecran / image) / 2f : 0f;
        float v = image < ecran ? (1f - image / ecran) / 2f : 0f;
        shader.updateTextureUniform(UNITE_VIDEO);
        shader.updateRenderTypeUniform(ElementShader.RenderType.TEXTURE);
        tampon.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
        QuadHelper.loadQuad(tampon, 0, l, 0, h, u, 1f - u, v, 1f - v, BLANC);
        tampon.draw();
    }

    private void dessinerTitre(ElementShader shader, float l, float h) {
        float hauteur = h * 0.036f;
        float largeur = hauteur * tailleTitre[0] / tailleTitre[1];
        if (largeur > l * 0.8f) {
            largeur = l * 0.8f;
            hauteur = largeur * tailleTitre[1] / tailleTitre[0];
        }
        float x = (l - largeur) / 2f;
        float y = h * 0.872f - hauteur;
        shader.updateTextureUniform(UNITE_TITRE);
        shader.updateRenderTypeUniform(ElementShader.RenderType.TEXTURE);
        tampon.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
        QuadHelper.loadQuad(tampon, x, x + largeur, y, y + hauteur, 0f, 1f, 0f, 1f, BLANC);
        tampon.draw();
    }

    private void dessinerBarre(float l, float h) {
        float trait = Math.max(1f, Math.round(h / 540f));
        float largeur = l * 0.44f;
        float hauteur = Math.max(8f, h * 0.016f);
        float x = Math.round((l - largeur) / 2f);
        float y = Math.round(h * 0.895f);
        rectangle(x - 2 * trait, y - 2 * trait, largeur + 4 * trait, hauteur + 4 * trait, OR);
        rectangle(x - trait, y - trait, largeur + 2 * trait, hauteur + 2 * trait, NUIT | 0xFF000000);
        float rempli = largeur * progression.valeur();
        rectangle(x, y, rempli, hauteur, OR);
        rectangle(x, y, rempli, hauteur * 0.4f, OR_CLAIR);
    }

    private void degrade(float haut, float bas, float l) {
        sommet(0, haut, TRANSPARENT);
        sommet(l, haut, TRANSPARENT);
        sommet(0, bas, OMBRE);
        sommet(l, bas, OMBRE);
    }

    private void sommet(float x, float y, int couleur) {
        tampon.pos(x, y).tex(0f, 0f).colour(couleur).endVertex();
    }

    private void rectangle(float x, float y, float l, float h, int couleur) {
        QuadHelper.loadQuad(tampon, x, x + l, y, y + h, 0f, 0f, 0f, 0f, couleur);
    }

    private void envoyerImage() {
        Video.Image image = video.prendre();
        if (image == null) return;
        glActiveTexture(GL_TEXTURE0 + UNITE_VIDEO);
        glBindTexture(GL_TEXTURE_2D, textureVideo);
        envoyer(image.pixels(), image.largeur(), image.hauteur(), GL_RGB,
                image.largeur() != videoL || image.hauteur() != videoH);
        videoL = image.largeur();
        videoH = image.hauteur();
        image.liberer();
    }

    private boolean chargerTitre() throws IOException {
        ByteBuffer png = Fichiers.natif("titre.png");
        if (png == null) return false;
        int[] l = new int[1];
        int[] h = new int[1];
        ByteBuffer pixels = STBImage.stbi_load_from_memory(png, l, h, new int[1], 4);
        MemoryUtil.memFree(png);
        if (pixels == null) return false;
        textureTitre = creerTexture(UNITE_TITRE);
        envoyer(pixels, l[0], h[0], GL_RGBA, true);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        STBImage.stbi_image_free(pixels);
        tailleTitre[0] = l[0];
        tailleTitre[1] = h[0];
        return true;
    }

    private static int creerTexture(int unite) {
        int texture = glGenTextures();
        glActiveTexture(GL_TEXTURE0 + unite);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return texture;
    }

    /** Envoie des pixels à la texture liée, puis remet les réglages d'envoi comme avant. */
    private static void envoyer(ByteBuffer pixels, int l, int h, int format, boolean nouvelle) {
        int[] noms = { GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_PIXELS };
        int[] avant = new int[noms.length];
        for (int i = 0; i < noms.length; i++) {
            avant[i] = glGetInteger(noms[i]);
            glPixelStorei(noms[i], i == 0 ? 1 : 0);
        }
        int pbo = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        if (nouvelle) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, l, h, 0, format, GL_UNSIGNED_BYTE, pixels);
        } else {
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, l, h, format, GL_UNSIGNED_BYTE, pixels);
        }
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pbo);
        for (int i = 0; i < noms.length; i++) glPixelStorei(noms[i], avant[i]);
    }

    /** Couleur au format attendu par NeoForge : alpha, bleu, vert, rouge. */
    private static int couleur(int r, int v, int b, int a) {
        return a << 24 | b << 16 | v << 8 | r;
    }

    void fermer() {
        video.close();
        son.close();
        int uniteAvant = glGetInteger(GL_ACTIVE_TEXTURE);
        for (int unite : new int[] { UNITE_VIDEO, UNITE_TITRE }) {
            glActiveTexture(GL_TEXTURE0 + unite);
            glBindTexture(GL_TEXTURE_2D, 0);
        }
        glActiveTexture(uniteAvant);
        glDeleteTextures(textureVideo);
        if (textureTitre != 0) glDeleteTextures(textureTitre);
        tampon.close();
    }
}
