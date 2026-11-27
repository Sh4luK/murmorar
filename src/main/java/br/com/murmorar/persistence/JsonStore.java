package br.com.murmorar.persistence;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.function.Function;

/**
 * Banco JSON em arquivo único.
 * - Lock exclusivo de processo (arquivo .lock): impede duas instâncias gravando o mesmo banco.
 * - Gravação atômica: escreve em .tmp, fsync, rename atômico sobre o original.
 * - Transação: snapshot em memória antes da operação; qualquer exceção restaura o estado anterior.
 * - Leituras operam sobre cópia profunda: nada fora de {@link #escrever} altera o estado persistido.
 */
public final class JsonStore implements AutoCloseable {

    private final Path arquivo;
    private final Path temporario;
    private final FileChannel canalLock;
    private final FileLock lock;
    private final ObjectMapper mapper;
    private Database db;

    public JsonStore(Path arquivo) throws IOException {
        this.arquivo = arquivo.toAbsolutePath();
        this.temporario = this.arquivo.resolveSibling(this.arquivo.getFileName() + ".tmp");
        this.mapper = criarMapper();

        Files.createDirectories(this.arquivo.getParent());
        this.canalLock = FileChannel.open(this.arquivo.resolveSibling(this.arquivo.getFileName() + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock l;
        try {
            l = canalLock.tryLock();
        } catch (IOException | RuntimeException e) {
            canalLock.close();
            throw e;
        }
        if (l == null) {
            canalLock.close();
            throw new IllegalStateException("Banco em uso por outra instância: " + this.arquivo);
        }
        this.lock = l;

        try {
            this.db = Files.exists(this.arquivo) ? carregar() : new Database();
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private Database carregar() throws IOException {
        Database carregado = mapper.readValue(arquivo.toFile(), Database.class);
        if (carregado.getVersao() > Database.VERSAO_ATUAL) {
            throw new IllegalStateException("Versão do banco (" + carregado.getVersao() + ") mais nova que a aplicação");
        }
        return carregado;
    }

    static ObjectMapper criarMapper() {
        return JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT)
                .enable(JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN)
                .visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
                .visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
                .visibility(PropertyAccessor.CREATOR, JsonAutoDetect.Visibility.ANY)
                .build();
    }

    public synchronized <T> T ler(Function<Database, T> consulta) {
        return consulta.apply(copiar(serializar(db)));
    }

    public synchronized <T> T escrever(Function<Database, T> operacao) {
        byte[] snapshot = serializar(db);
        try {
            T resultado = operacao.apply(db);
            gravar(serializar(db));
            return resultado;
        } catch (RuntimeException e) {
            db = copiar(snapshot);
            throw e;
        }
    }

    private void gravar(byte[] dados) {
        try (FileChannel canal = FileChannel.open(temporario, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer buffer = ByteBuffer.wrap(dados);
            while (buffer.hasRemaining()) {
                canal.write(buffer);
            }
            canal.force(true);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar " + temporario, e);
        }
        try {
            Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao substituir " + arquivo, e);
        }
    }

    private byte[] serializar(Database origem) {
        try {
            return mapper.writeValueAsBytes(origem);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Database copiar(byte[] dados) {
        try {
            return mapper.readValue(dados, Database.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path getArquivo() {
        return arquivo;
    }

    @Override
    public synchronized void close() throws IOException {
        try {
            if (lock != null && lock.isValid()) {
                lock.release();
            }
        } finally {
            canalLock.close();
        }
    }
}
