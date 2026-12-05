package ifrs.computacao.biblioteca.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Guarda as imagens de capa na pasta "covers", ao lado do banco
 * (biblioteca.db). No banco fica só o caminho relativo, ex.:
 * "covers/3f2a....jpg".
 */
public final class CoverStorage {

    public static final Path COVERS_DIR = Paths.get("covers");

    /** Formatos que o JavaFX consegue exibir. */
    public static final List<String> EXTENSIONS = List.of("png", "jpg", "jpeg", "gif", "bmp");

    public static final long MAX_BYTES = 10L * 1024 * 1024; // 10 MB

    private CoverStorage() {
    }

    /** Retorna uma mensagem de erro, ou null se o arquivo puder ser usado. */
    public static String validate(File file) {
        if (file == null || !file.isFile()) {
            return "Arquivo de imagem não encontrado.";
        }
        if (!EXTENSIONS.contains(extension(file.getName()))) {
            return "Formato não suportado. Use JPG, PNG, GIF ou BMP.";
        }
        if (file.length() > MAX_BYTES) {
            return "A imagem passa de 10 MB. Escolha um arquivo menor.";
        }
        return null;
    }

    /** Copia a imagem para a pasta de capas e devolve o caminho a salvar no banco. */
    public static String store(File file) throws IOException {
        Files.createDirectories(COVERS_DIR);
        String name = UUID.randomUUID() + "." + extension(file.getName());
        Path target = COVERS_DIR.resolve(name);
        Files.copy(file.toPath(), target, StandardCopyOption.REPLACE_EXISTING);
        return COVERS_DIR.getFileName() + "/" + name;
    }

    /** Converte o valor salvo no banco em uma URL que o {@code Image} entende. */
    public static String toUrl(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        String lower = stored.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http:") || lower.startsWith("https:")
                || lower.startsWith("file:") || lower.startsWith("jar:")) {
            return stored;
        }
        Path path = Paths.get(stored);
        return Files.exists(path) ? path.toAbsolutePath().toUri().toString() : null;
    }

    /** Apaga uma capa da pasta "covers" (ignora caminhos de fora dela). */
    public static void deleteQuietly(String stored) {
        if (stored == null || stored.isBlank()) {
            return;
        }
        try {
            Path path = Paths.get(stored).toAbsolutePath().normalize();
            if (path.startsWith(COVERS_DIR.toAbsolutePath().normalize())) {
                Files.deleteIfExists(path);
            }
        } catch (Exception ignored) {
            // Capa antiga que não pôde ser apagada não impede o uso do app
        }
    }

    private static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
