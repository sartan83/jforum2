package net.jforum;

import net.jforum.view.install.ParseDBDumpFile;
import net.jforum.view.install.ParseDBStructFile;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.scan.StandardJarScanner;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;

/**
 * Standalone embedded Tomcat 10.1 launcher for JForum 2 (Java 21 + Jakarta EE 10).
 * Automatically bootstraps an embedded HSQLDB database and {@code jforum-custom.conf}
 * on first run so the forum starts immediately without the manual install wizard.
 */
public class JForumServer {

    public static final int DEFAULT_PORT = 8080;

    private final int requestedPort;
    private final Path webappDir;
    private final Path dataDir;
    private Tomcat tomcat;
    private int actualPort = -1;

    public JForumServer() {
        this(resolvePort(new String[0]));
    }

    public JForumServer(int port) {
        this(port, detectWebappDir(), null);
    }

    public JForumServer(int port, Path webappDir, Path dataDir) {
        this.requestedPort = port;
        this.webappDir = webappDir.toAbsolutePath().normalize();
        this.dataDir = (dataDir != null
                ? dataDir
                : this.webappDir.resolve("tmp").resolve("jforum-data")).toAbsolutePath().normalize();
    }

    public static void main(String[] args) throws Exception {
        int port = resolvePort(args);
        JForumServer server = new JForumServer(port);
        server.start();
        System.out.println("JForum 2 (Java 21 + WorldWindJava) listening on http://localhost:"
                + server.getPort() + "/forums/list.page");
        System.out.println("Geospatial Hub available at http://localhost:"
                + server.getPort() + "/geo/list.page");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.stop();
            } catch (Exception ignored) {
                // ignore shutdown errors
            }
        }));
        server.await();
    }

    public synchronized void start() throws Exception {
        if (tomcat != null) {
            return;
        }

        Files.createDirectories(dataDir);
        Files.createDirectories(webappDir.resolve("tmp"));
        bootstrapDatabaseIfNeeded();

        Path tomcatBase = dataDir.resolve("tomcat-base");
        Files.createDirectories(tomcatBase);

        Tomcat instance = new Tomcat();
        instance.setBaseDir(tomcatBase.toString());
        instance.setPort(requestedPort);
        Connector connector = instance.getConnector();
        connector.setProperty("address", "127.0.0.1");

        Context ctx = instance.addWebapp("", webappDir.toString());
        ctx.setParentClassLoader(JForumServer.class.getClassLoader());
        if (ctx.getJarScanner() instanceof StandardJarScanner scanner) {
            scanner.setScanClassPath(false);
            scanner.setScanBootstrapClassPath(false);
        }

        instance.start();
        this.tomcat = instance;
        this.actualPort = instance.getConnector().getLocalPort();
    }

    public void await() {
        if (tomcat != null) {
            tomcat.getServer().await();
        }
    }

    public synchronized void stop() throws LifecycleException {
        if (tomcat != null) {
            try {
                tomcat.stop();
            } finally {
                try {
                    tomcat.destroy();
                } finally {
                    tomcat = null;
                    actualPort = -1;
                }
            }
        }
    }

    public int getPort() {
        return actualPort;
    }

    public Path getWebappDir() {
        return webappDir;
    }

    public Path getDataDir() {
        return dataDir;
    }

    public static int resolvePort(String[] args) {
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if ("--port".equals(arg) && i + 1 < args.length) {
                    return parsePort(args[i + 1], DEFAULT_PORT);
                }
                if (arg != null && arg.startsWith("--port=")) {
                    return parsePort(arg.substring("--port=".length()), DEFAULT_PORT);
                }
            }
        }

        String jforumPort = System.getenv("JFORUM_PORT");
        if (jforumPort != null && !jforumPort.isBlank()) {
            return parsePort(jforumPort, DEFAULT_PORT);
        }

        String portEnv = System.getenv("PORT");
        if (portEnv != null && !portEnv.isBlank()) {
            return parsePort(portEnv, DEFAULT_PORT);
        }

        return DEFAULT_PORT;
    }

    public static Path detectWebappDir() {
        Path cwd = Paths.get("").toAbsolutePath().normalize();
        Path[] candidates = new Path[] {
                cwd.resolve("jforum-web").resolve("src").resolve("main").resolve("webapp"),
                cwd.resolve("src").resolve("main").resolve("webapp"),
                cwd.resolve("jforum-web").resolve("target").resolve("jforum"),
                cwd.resolve("target").resolve("jforum")
        };

        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate) && Files.exists(candidate.resolve("WEB-INF").resolve("web.xml"))) {
                return candidate;
            }
        }

        throw new IllegalStateException(
                "Could not locate JForum webapp directory from working directory: " + cwd);
    }

    private void bootstrapDatabaseIfNeeded() throws Exception {
        Path configDir = webappDir.resolve("WEB-INF").resolve("config");
        Path customConf = configDir.resolve("jforum-custom.conf");
        if (Files.exists(customConf)) {
            return;
        }

        Path hsqldbDir = dataDir.resolve("hsqldb");
        Path luceneDir = dataDir.resolve("lucene");
        Files.createDirectories(hsqldbDir);
        Files.createDirectories(luceneDir);

        String dbFilePath = hsqldbDir.resolve("jforum").toAbsolutePath().normalize().toString().replace('\\', '/');
        String jdbcUrl = "jdbc:hsqldb:file:" + dbFilePath + ";user=sa;password=";

        Class.forName("org.hsqldb.jdbcDriver");
        Path structSql = configDir.resolve("database").resolve("hsqldb").resolve("hsqldb_db_struct.sql");
        Path dumpSql = configDir.resolve("database").resolve("hsqldb").resolve("hsqldb_data_dump.sql");

        try (Connection conn = DriverManager.getConnection(jdbcUrl)) {
            conn.setAutoCommit(false);
            executeSqlStatements(conn, ParseDBStructFile.parse(structSql.toString()));
            executeSqlStatements(conn, ParseDBDumpFile.parse(dumpSql.toString()));
            conn.commit();
            try (Statement s = conn.createStatement()) {
                s.execute("CHECKPOINT");
            }
        }

        int linkPort = requestedPort > 0 ? requestedPort : DEFAULT_PORT;
        Properties props = new Properties();
        props.setProperty("database.driver.name", "hsqldb");
        props.setProperty("database.connection.implementation", SimpleConnection.class.getName());
        props.setProperty("database.connection.driver", "org.hsqldb.jdbcDriver");
        props.setProperty("database.connection.string", jdbcUrl);
        props.setProperty("database.connection.username", "sa");
        props.setProperty("database.connection.password", "");
        props.setProperty("database.connection.host", "localhost");
        props.setProperty("database.connection.dbname", "jforum");
        props.setProperty("database.support.autokeys", "false");
        props.setProperty("database.support.subqueries", "true");
        props.setProperty("dao.driver", "net.jforum.dao.hsqldb.HsqldbDataAccessDriver");
        props.setProperty("installed", "true");
        props.setProperty("forum.link", "http://localhost:" + linkPort + "/");
        props.setProperty("homepage.link", "http://localhost:" + linkPort + "/");
        props.setProperty("lucene.index.write.path", luceneDir.toString().replace('\\', '/'));
        props.setProperty("file.changes.delay", "0");

        try (OutputStream out = Files.newOutputStream(customConf)) {
            props.store(out, "Auto-bootstrapped by JForumServer (embedded HSQLDB)");
        }
    }

    @SuppressWarnings("rawtypes")
    private static void executeSqlStatements(Connection conn, List statements) throws SQLException {
        for (Object obj : statements) {
            String query = obj == null ? null : obj.toString().trim();
            if (query == null || query.isEmpty()) {
                continue;
            }
            try (Statement st = conn.createStatement()) {
                if (query.regionMatches(true, 0, "SELECT", 0, 6)) {
                    st.executeQuery(query);
                } else {
                    st.executeUpdate(query);
                }
            }
        }
    }

    private static int parsePort(String raw, int fallback) {
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed >= 0 && parsed <= 65535 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
