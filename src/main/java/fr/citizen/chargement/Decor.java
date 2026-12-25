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

/** Dessine la vidéo, le titre, la barre de progression et le réglage du volume. */
final class Decor {
    // Unités de texture que Minecraft n'utilise pas.
    private static final int UNITE_VIDEO = 13;
    private static final int UNITE_TITRE = 14;
    private static final int UNITE_SIGNES = 15;

    // volume.png : haut-parleur, muet, chiffres de 0 à 9, signe %.
    private static final int SIGNES = 13;
    private static final int HAUT_PARLEUR = 0;
    private static final int MUET = 1;
    private static final int CHIFFRE_0 = 2;
    private static final int POUR_CENT = 12;

    private static final int BLANC = 0xFFFFFFFF;
    private static final int OR = couleur(214, 172, 74, 255);
    private static final int OR_CLAIR = couleur(255, 226, 140, 255);
    private static final int NUIT = couleur(9, 14, 28, 215);
    private static final int OMBRE = couleur(0, 0, 0, 190);
    private static final int TRANSPARENT = couleur(0, 0, 0, 0);

    private final Video video;
    private final Son son;
    private final Volume volume;
    private final Progression progression = new Progression();
    private final boolean avecBarre;
    private final boolean avecTitre;
    private final SimpleBufferBuilder tampon = new SimpleBufferBuilder(1024);
    private final int[] tailleTitre = new int[2];
    private final boolean avecVolume;

    private int textureVideo;
    private int textureTitre;
    private int textureSignes;
    private int videoL;
    private int videoH;

    Decor(Properties p, Volume volume) throws IOException {
        this.volume = volume;
        Properties v = Fichiers.proprietes("video.properties");
        avecBarre = Boolean.parseBoolean(p.getProperty("barre", "true"));
        video = new Video(Double.parseDouble(v.getProperty("ips", "24")));
        son = new Son(volume);
        textureVideo = creerTexture(UNITE_VIDEO);
        boolean titre = Boolean.parseBoolean(p.getProperty("titre", "true"));
        textureTitre = titre ? chargerImage("titre.png", UNITE_TITRE, tailleTitre) : 0;
        avecTitre = textureTitre != 0;
        textureSignes = chargerImage("volume.png", UNITE_SIGNES, new int[2]);
        avecVolume = textureSignes != 0;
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
        Volume.Zone zone = Volume.Zone.pour(l, h);
        if (avecBarre || avecTitre || avecVolume) {
            shader.updateRenderTypeUniform(ElementShader.RenderType.BAR);
            tampon.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
            degrade(h * 0.70f, h, l);
            if (avecBarre) dessinerBarre(l, h);
            if (avecVolume) dessinerCurseur(zone, h);
            tampon.draw();
        }
        if (avecTitre) dessinerTitre(shader, l, h);
        if (avecVolume) dessinerSignes(shader, zone);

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

    private void dessinerCurseur(Volume.Zone z, float h) {
        float trait = Math.max(1f, Math.round(h / 540f));
        float demi = Math.max(2f, Math.round(h * 0.0045f));
        float bouton = z.debut() + (z.fin() - z.debut()) * volume.valeur();
        rectangle(z.debut() - trait, z.milieu() - demi - trait, z.fin() - z.debut() + 2 * trait, 2 * (demi + trait), OR);
        rectangle(z.debut(), z.milieu() - demi, z.fin() - z.debut(), 2 * demi, NUIT | 0xFF000000);
        rectangle(z.debut(), z.milieu() - demi, bouton - z.debut(), 2 * demi, OR);
        float r = z.taille() * (volume.enAvant() ? 0.34f : 0.27f);
        losange(bouton, z.milieu(), r + 2 * trait, NUIT | 0xFF000000);
        losange(bouton, z.milieu(), r, volume.enAvant() ? OR_CLAIR : OR);
    }

    private void losange(float x, float y, float r, int couleur) {
        sommet(x - r, y, couleur);
        sommet(x, y - r, couleur);
        sommet(x, y + r, couleur);
        sommet(x + r, y, couleur);
    }

    private void dessinerSignes(ElementShader shader, Volume.Zone z) {
        int couleur = volume.enAvant() ? BLANC : OR_CLAIR;
        int p = volume.pourcent();
        shader.updateTextureUniform(UNITE_SIGNES);
        shader.updateRenderTypeUniform(ElementShader.RenderType.TEXTURE);
        tampon.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
        signe(p == 0 ? MUET : HAUT_PARLEUR, z.icone(), z.milieu(), z.taille(), couleur);
        float taille = z.taille() * 0.85f;
        float pas = taille * 0.56f;
        float x = z.texte();
        if (p >= 100) x = signeSuivant(p / 100, x, z.milieu(), taille, pas, couleur);
        if (p >= 10) x = signeSuivant(p / 10 % 10, x, z.milieu(), taille, pas, couleur);
        x = signeSuivant(p % 10, x, z.milieu(), taille, pas, couleur);
        signe(POUR_CENT, x + pas * 0.15f, z.milieu(), taille, couleur);
        tampon.draw();
    }

    private float signeSuivant(int chiffre, float x, float milieu, float taille, float pas, int couleur) {
        signe(CHIFFRE_0 + chiffre, x, milieu, taille, couleur);
        return x + pas;
    }

    private void signe(int rang, float x, float milieu, float taille, int couleur) {
        float u = rang / (float) SIGNES;
        QuadHelper.loadQuad(tampon, x, x + taille, milieu - taille / 2f, milieu + taille / 2f,
                u, u + 1f / SIGNES, 0f, 1f, couleur);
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

    /** Charge une image PNG du mod. Renvoie 0 si elle est absente ou illisible. */
    private static int chargerImage(String nom, int unite, int[] taille) throws IOException {
        ByteBuffer png = Fichiers.natif(nom);
        if (png == null) return 0;
        int[] l = new int[1];
        int[] h = new int[1];
        ByteBuffer pixels = STBImage.stbi_load_from_memory(png, l, h, new int[1], 4);
        MemoryUtil.memFree(png);
        if (pixels == null) return 0;
        int texture = creerTexture(unite);
        envoyer(pixels, l[0], h[0], GL_RGBA, true);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        STBImage.stbi_image_free(pixels);
        taille[0] = l[0];
        taille[1] = h[0];
        return texture;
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
        for (int unite : new int[] { UNITE_VIDEO, UNITE_TITRE, UNITE_SIGNES }) {
            glActiveTexture(GL_TEXTURE0 + unite);
            glBindTexture(GL_TEXTURE_2D, 0);
        }
        glActiveTexture(uniteAvant);
        glDeleteTextures(textureVideo);
        if (textureTitre != 0) glDeleteTextures(textureTitre);
        if (textureSignes != 0) glDeleteTextures(textureSignes);
        tampon.close();
    }
}
