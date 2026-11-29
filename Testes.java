import java.sql.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.logging.Logger;

public class Testes {
    static String modo = "ok";
    static String sql;
    static Map<Integer,String> parametros = new HashMap<>();
    static int fechados, total, falhas;
    static boolean preparado;
    static <T> T proxy(Class<T> tipo, InvocationHandler h) {
        return tipo.cast(Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[]{tipo}, h));
    }
    static Connection conexao() throws SQLException {
        if (modo.equals("conexao")) throw new SQLException("conexao simulada");
        return proxy(Connection.class, (p,m,a) -> {
            if (m.getName().equals("close")) { fechados++; return null; }
            if (m.getName().equals("createStatement") || m.getName().equals("prepareStatement")) {
                if (modo.equals("statement")) throw new SQLException("statement simulado");
                preparado = m.getName().equals("prepareStatement");
                if (preparado) sql = (String)a[0];
                return Proxy.newProxyInstance(Statement.class.getClassLoader(), new Class<?>[]{preparado ? PreparedStatement.class : Statement.class}, (q,n,b) -> {
                    switch(n.getName()) {
                        case "close": fechados++; return null;
                        case "setString": parametros.put((Integer)b[0], (String)b[1]); return null;
                        case "executeQuery":
                            if (!preparado) sql = (String)b[0];
                            if (modo.equals("query")) throw new SQLException("query simulada");
                            return proxy(ResultSet.class, (r,k,c) -> {
                                switch(k.getName()) {
                                    case "close": fechados++; return null;
                                    case "next": if (modo.equals("next")) throw new SQLException("next simulado"); return modo.equals("ok") || modo.equals("nome");
                                    case "getString": if (modo.equals("nome")) throw new SQLException("nome simulado"); return "Pessoa Teste";
                                    default: throw new UnsupportedOperationException(k.getName());
                                }
                            });
                        default: throw new UnsupportedOperationException(n.getName());
                    }
                });
            }
            throw new UnsupportedOperationException(m.getName());
        });
    }
    static void caso(String id, Object esperado, Object observado) {
        boolean ok = Objects.equals(esperado, observado); total++; if (!ok) falhas++;
        System.out.println(id+" | esperado="+esperado+" | observado="+observado+" | "+(ok?"PASSOU":"FALHOU"));
    }
    static String revisadoErro(AutenticacaoRevisada r) {
        try { r.autenticar("ana","teste"); return "sem excecao"; } catch(SQLException e) { return "SQLException"; }
    }
    public static void main(String[] args) throws Exception {
        Driver d = new Driver() {
            public boolean acceptsURL(String u) { return u.startsWith("jdbc:mysql:"); }
            public Connection connect(String u, Properties p) throws SQLException { return acceptsURL(u)?conexao():null; }
            public DriverPropertyInfo[] getPropertyInfo(String u, Properties p){return new DriverPropertyInfo[0];}
            public int getMajorVersion(){return 1;} public int getMinorVersion(){return 0;}
            public boolean jdbcCompliant(){return false;} public Logger getParentLogger(){return Logger.getGlobal();}
        };
        DriverManager.registerDriver(d);
        try {
            modo="ok"; caso("L01",true,new AutenticacaoLegada().abrirConexao()!=null);
            modo="conexao"; caso("L02",null,new AutenticacaoLegada().abrirConexao());
            modo="ok"; AutenticacaoLegada l=new AutenticacaoLegada(); fechados=0;
            caso("L03",true,l.autenticar("ana","teste")); caso("L04",3,fechados);
            modo="vazio"; caso("L05",false,l.autenticar("ana","errada")); caso("L06","",l.getUltimoUsuario());
            caso("L07",false,new AutenticacaoLegada().autenticar("ana","errada"));
            for(String x:new String[]{"conexao","statement","query","next","nome"}) { modo=x; caso("L-"+x,false,new AutenticacaoLegada().autenticar("ana","teste")); }
            modo="vazio"; new AutenticacaoLegada().autenticar("O'Neil","teste"); caso("L08",false,sql.contains("O'Neil"));
            AutenticacaoRevisada r=new AutenticacaoRevisada(Testes::conexao);
            modo="ok"; fechados=0; caso("R01",true,r.autenticar("ana","teste")); caso("R02",3,fechados);
            modo="vazio"; caso("R03",false,r.autenticar("ana","errada")); caso("R04","",r.getUltimoUsuario());
            modo="ok"; caso("R05",false,r.autenticar(null,"teste")); caso("R06",false,r.autenticar(" ","teste")); caso("R07",false,r.autenticar("ana","")); caso("R08",false,r.autenticar("ana",null));
            modo="vazio"; r.autenticar("O'Neil","teste"); caso("R09",true,sql.contains("?") && !sql.contains("O'Neil") && "O'Neil".equals(parametros.get(1)));
            for(String x:new String[]{"conexao","statement","query","next","nome"}) { modo=x; caso("R-"+x,"SQLException",revisadoErro(r)); }
            modo="query"; fechados=0; revisadoErro(r); caso("R10",2,fechados);
        } finally { DriverManager.deregisterDriver(d); }
        System.out.println("TOTAL="+total+" FALHAS="+falhas+" (falhas do legado sao esperadas na demonstracao)");
        if(falhas!=4) throw new AssertionError("Quantidade de falhas diferente da prevista");
    }
}
