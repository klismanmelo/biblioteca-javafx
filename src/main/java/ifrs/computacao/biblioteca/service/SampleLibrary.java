package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.util.CoverStorage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Livros de exemplo (fantasia, filosofia e romance), cadastrados uma única
 * vez com a capa baixada da Open Library. Provisório: serve para popular a
 * biblioteca enquanto o app é desenvolvido.
 *
 * <p>Um livro só entra se a capa for baixada; se faltar internet, a
 * importação tenta de novo na próxima vez que o app abrir. Depois que todos
 * entram, um arquivo marcador impede nova importação (assim, um exemplo
 * excluído não volta).</p>
 */
public class SampleLibrary {

    public static final String DEFAULT_COVERS_URL = "https://covers.openlibrary.org/b/id/";

    /** Marca que a importação já foi concluída. */
    public static final Path MARKER = CoverStorage.COVERS_DIR.resolve(".exemplos-importados");

    record SampleBook(String title, String author, String genre, Integer year, Integer pages,
            String language, BookStatus status, Integer rating, String tags,
            String description, long coverId) {
    }

    static final List<SampleBook> BOOKS = List.of(
            // FANTASIA
            new SampleBook("O Hobbit", "J.R.R. Tolkien", "Fantasia", 1937, 310, "Português",
                    BookStatus.COMPLETED, 5, "aventura, clássico",
                    "Bilbo Bolseiro deixa o conforto da sua toca para acompanhar treze anões "
                            + "e um mago numa jornada até a montanha guardada pelo dragão Smaug.",
                    14627509),
            new SampleBook("A Sociedade do Anel", "J.R.R. Tolkien", "Fantasia", 1954, 492, "Português",
                    BookStatus.READING, null, "aventura, épico",
                    "Frodo recebe um anel de poder perigoso e parte com oito companheiros para "
                            + "destruí-lo antes que o Senhor do Escuro o recupere.",
                    14627060),
            new SampleBook("Harry Potter e a Pedra Filosofal", "J.K. Rowling", "Fantasia", 1997, 264,
                    "Português", BookStatus.COMPLETED, 4, "magia, escola",
                    "No seu aniversário de onze anos, Harry descobre que é bruxo e começa a "
                            + "estudar em Hogwarts, onde um mistério envolve uma pedra lendária.",
                    15155833),
            new SampleBook("O Nome do Vento", "Patrick Rothfuss", "Fantasia", 2007, 656, "Português",
                    BookStatus.TO_READ, null, "magia, música",
                    "Kvothe, hoje um estalajadeiro discreto, conta a própria história: da "
                            + "trupe de artistas à universidade onde aprendeu a nomear o vento.",
                    11480483),

            // FILOSOFIA
            new SampleBook("Meditações", "Marco Aurélio", "Filosofia", 180, 189, "Português",
                    BookStatus.READING, null, "estoicismo",
                    "Anotações pessoais do imperador romano sobre dever, autocontrole e a "
                            + "aceitação daquilo que não depende de nós.",
                    13202688),
            new SampleBook("O Mundo de Sofia", "Jostein Gaarder", "Filosofia", 1991, 560, "Português",
                    BookStatus.COMPLETED, 5, "introdução, romance filosófico",
                    "Sofia passa a receber cartas misteriosas com perguntas como \"Quem é você?\" "
                            + "e, por meio delas, percorre a história da filosofia.",
                    10563354),
            new SampleBook("Além do Bem e do Mal", "Friedrich Nietzsche", "Filosofia", 1886, 240,
                    "Português", BookStatus.TO_READ, null, "moral",
                    "Nietzsche questiona os valores morais tradicionais e propõe uma filosofia "
                            + "que vá além das oposições entre bem e mal.",
                    8245356),
            new SampleBook("O Mito de Sísifo", "Albert Camus", "Filosofia", 1942, 212, "Português",
                    BookStatus.WISHLIST, null, "absurdo, ensaio",
                    "Ensaio sobre o absurdo: se a vida não tem um sentido dado, como viver? "
                            + "Camus responde com a figura de Sísifo.",
                    12726570),
            new SampleBook("A República", "Platão", "Filosofia", null, 397, "Português",
                    BookStatus.PAUSED, 4, "clássico, política",
                    "Em forma de diálogo, Sócrates investiga o que é a justiça e imagina "
                            + "como seria uma cidade ideal.",
                    14418448),

            // ROMANCE
            new SampleBook("Orgulho e Preconceito", "Jane Austen", "Romance", 1813, 351, "Português",
                    BookStatus.COMPLETED, 5, "clássico",
                    "Elizabeth Bennet e o orgulhoso Sr. Darcy precisam superar as primeiras "
                            + "impressões e as convenções sociais da Inglaterra rural.",
                    14348537),
            new SampleBook("Dom Casmurro", "Machado de Assis", "Romance", 1899, 256, "Português",
                    BookStatus.COMPLETED, 5, "clássico, literatura brasileira",
                    "Bento Santiago revisita a juventude e o ciúme que moldou sua vida ao lado "
                            + "de Capitu.",
                    647501),
            new SampleBook("Jane Eyre", "Charlotte Brontë", "Romance", 1847, 480, "Português",
                    BookStatus.AVAILABLE, null, "clássico",
                    "Órfã e independente, Jane se torna governanta em Thornfield Hall e se "
                            + "envolve com o enigmático Sr. Rochester.",
                    8235363),
            new SampleBook("Cem Anos de Solidão", "Gabriel García Márquez", "Romance", 1967, 432,
                    "Português", BookStatus.TO_READ, null, "realismo mágico",
                    "A saga da família Buendía ao longo de sete gerações na cidade fictícia "
                            + "de Macondo.",
                    12627383));

    /** Baixa os bytes de uma capa (trocável nos testes). */
    interface CoverDownloader {
        byte[] download(long coverId) throws IOException, InterruptedException;
    }

    private final BookService bookService;
    private final CoverDownloader downloader;

    public SampleLibrary(BookService bookService) {
        this(bookService, httpDownloader(DEFAULT_COVERS_URL));
    }

    SampleLibrary(BookService bookService, CoverDownloader downloader) {
        this.bookService = bookService;
        this.downloader = downloader;
    }

    private static CoverDownloader httpDownloader(String baseUrl) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        return coverId -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + coverId + "-L.jpg"))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException("capa indisponível (HTTP " + response.statusCode() + ")");
            }
            return response.body();
        };
    }

    /**
     * Cadastra os livros de exemplo que ainda não existem.
     *
     * @return quantos livros foram cadastrados agora
     */
    public int importIfNeeded() {
        if (Files.exists(MARKER)) {
            return 0;
        }

        Set<String> existingTitles = bookService.listBooks().stream()
                .map(b -> b.getTitle().toLowerCase())
                .collect(Collectors.toSet());

        int imported = 0;
        boolean allDone = true;

        for (SampleBook sample : BOOKS) {
            if (existingTitles.contains(sample.title().toLowerCase())) {
                continue;
            }
            try {
                String cover = downloadCover(sample.coverId());
                try {
                    bookService.registerBook(toInput(sample, cover));
                    imported++;
                } catch (RuntimeException e) {
                    CoverStorage.deleteQuietly(cover);
                    throw e;
                }
            } catch (Exception e) {
                allDone = false;
                System.err.println("Livro de exemplo não importado (" + sample.title() + "): "
                        + e.getMessage());
            }
        }

        if (allDone) {
            try {
                Files.createDirectories(MARKER.getParent());
                Files.writeString(MARKER, "Livros de exemplo já importados.\n");
            } catch (IOException ignored) {
                // Sem marcador, a próxima execução só pula os títulos existentes
            }
        }
        return imported;
    }

    private BookInput toInput(SampleBook s, String cover) {
        return new BookInput(s.title(), null, List.of(s.author()), null, null, s.genre(),
                s.language(), s.pages() == null ? null : s.pages().toString(),
                s.year() == null ? null : s.year().toString(), s.status(), BookPriority.MEDIUM,
                s.tags(), s.rating(), s.description(), cover);
    }

    /** Baixa a capa e salva na pasta "covers". Retorna o caminho salvo. */
    private String downloadCover(long coverId) throws IOException, InterruptedException {
        byte[] bytes = downloader.download(coverId);

        // A Open Library devolve uma imagem minúscula quando não tem a capa
        boolean isJpeg = bytes != null && bytes.length > 2
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8;
        if (!isJpeg || bytes.length < 2_000) {
            throw new IOException("capa indisponível");
        }

        Files.createDirectories(CoverStorage.COVERS_DIR);
        String name = UUID.randomUUID() + ".jpg";
        Files.write(CoverStorage.COVERS_DIR.resolve(name), bytes);
        return CoverStorage.COVERS_DIR.getFileName() + "/" + name;
    }
}
