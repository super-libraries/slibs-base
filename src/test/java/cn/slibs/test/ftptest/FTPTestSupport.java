package cn.slibs.test.ftptest;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static com.iofairy.top.S.isBlank;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * FTP/FTPS/SFTP 测试基类。<br>
 * 可参考 {@code /ftp-test.properties.example} 模板填写本地配置。
 *
 * @author GG
 * @version 1.0
 * @date 2026/12/9 16:40
 */
public class FTPTestSupport {
    static final Properties PROPERTIES = new Properties();

    static {
        try (InputStream is = FTPTestSupport.class.getResourceAsStream("/ftp-test.properties");
             Reader reader = is == null ? null : new InputStreamReader(is, StandardCharsets.UTF_8)) {
            if (reader != null) PROPERTIES.load(reader);
        } catch (IOException e) {
            System.err.println("加载 /ftp-test.properties 失败：" + e.getMessage());
        }
    }

    /** FTP 服务器连接信息 */
    protected static final ServerInfo FTP_SERVER = ServerInfo.of("ftp", 21);
    /** FTPS 服务器连接信息 */
    protected static final ServerInfo FTPS_SERVER = ServerInfo.of("ftps", 21);
    /** SFTP 服务器连接信息 */
    protected static final ServerInfo SFTP_SERVER = ServerInfo.of("sftp", 22);

    /**
     * 断言测试服务器已配置，未配置时跳过整个测试类
     *
     * @param serverInfo 服务器连接信息
     * @param serverName 服务器名称（用于跳过原因提示）
     */
    protected static void assumeConfigured(ServerInfo serverInfo, String serverName) {
        assumeTrue(serverInfo.configured,
                "未配置 [" + serverName + "] 测试服务器（ftp-test.properties 或同名环境变量），已跳过");
    }

    static String lookup(String propertyKey, String envKey) {
        String value = PROPERTIES.getProperty(propertyKey);
        return isBlank(value) ? System.getenv(envKey) : value.trim();
    }

    static class ServerInfo {
        final String host;
        final int port;
        final String username;
        final String password;
        final boolean configured;

        private ServerInfo(String host, int port, String username, String password) {
            this.host = host;
            this.port = port;
            this.username = username;
            this.password = password;
            this.configured = !isBlank(host) && !isBlank(username) && !isBlank(password);
        }

        static ServerInfo of(String prefix, int defaultPort) {
            String upperPrefix = prefix.toUpperCase();
            String host = lookup(prefix + ".host", upperPrefix + "_HOST");
            String portStr = lookup(prefix + ".port", upperPrefix + "_PORT");
            int port = isBlank(portStr) ? defaultPort : Integer.parseInt(portStr.trim());
            String username = lookup(prefix + ".username", upperPrefix + "_USERNAME");
            String password = lookup(prefix + ".password", upperPrefix + "_PASSWORD");
            return new ServerInfo(host, port, username, password);
        }
    }
}
