import java.sql.*;
import java.util.Objects;

/** Autenticação JDBC com estado reiniciado e recursos fechados. */
public class AutenticacaoRevisada {
    @FunctionalInterface
    public interface FonteConexao { Connection abrir() throws SQLException; }
    private final FonteConexao fonte;
    private String ultimoUsuario = "";

    public AutenticacaoRevisada(FonteConexao fonte) {
        this.fonte = Objects.requireNonNull(fonte);
    }

    // Configuração externa: não inserir credenciais no repositório.
    public static AutenticacaoRevisada porAmbiente() {
        return new AutenticacaoRevisada(() -> DriverManager.getConnection(
            System.getenv("DB_URL"), System.getenv("DB_USER"), System.getenv("DB_PASSWORD")));
    }

    public Connection abrirConexao() throws SQLException {
        return fonte.abrir();
    }

    public boolean autenticar(String usuario, String senha) throws SQLException {
        ultimoUsuario = "";
        if (usuario == null || usuario.trim().isEmpty() || senha == null || senha.isEmpty()) {
            return false;
        }
        String sql = "SELECT nome FROM usuarios WHERE usuario = ? AND senha = ?";
        String nome;
        // Parâmetros separados do SQL; fechamento inclusive em falhas.
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = conexao.prepareStatement(sql)) {
            comando.setString(1, usuario);
            comando.setString(2, senha);
            try (ResultSet resultado = comando.executeQuery()) {
                if (!resultado.next()) return false;
                nome = resultado.getString("nome");
            }
        }
        ultimoUsuario = nome;
        return true;
    }

    public String getUltimoUsuario() { return ultimoUsuario; }
}
