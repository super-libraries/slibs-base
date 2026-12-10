package cn.slibs.test.ftptest;

import cn.slibs.base.ftp.FTPConfig;
import cn.slibs.base.ftp.FTPFactory;
import cn.slibs.base.ftp.UnifiedFTP;
import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPMode;
import cn.slibs.base.ftp.base.FTPType;
import cn.slibs.base.ftp.listener.FTPCommandListener;
import com.iofairy.tcf.Close;
import lombok.SneakyThrows;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * test.rebex.net 公共只读演示服务器（demo/password）三协议冒烟测试。
 * 仅做只读回环验证（ls/cd/fileInfo/下载），不依赖本地配置，可随时手动运行：
 * {@code mvn test -Dgroups=smoke}
 *
 * @author GG
 * @version 1.0
 * @date 2026/12/9 16:50
 */
@Tag("smoke")
public class RebexSmokeTest {
    static final String HOST = "test.rebex.net";
    static final String USERNAME = "demo";
    static final String PASSWORD = "password";

    @Test
    @SneakyThrows
    void smokeFTP() {
        UnifiedFTP ftp = FTPFactory.buildLoggedInFTP(FTPConfig.builder(HOST, 21, USERNAME, PASSWORD, FTPType.FTP)
                .ftpMode(FTPMode.PASV)
                .protocolCommandListener(new FTPCommandListener())
                .build());
        try {
            smoke(ftp);
        } finally {
            Close.close(ftp);
        }
    }

    @Test
    @SneakyThrows
    void smokeFTPS() {
        UnifiedFTP ftps = FTPFactory.buildLoggedInFTP(FTPConfig.builder(HOST, 21, USERNAME, PASSWORD, FTPType.FTPS)
                .ftpMode(FTPMode.PASV)
                .isSessionReuse(true)
                .protocolCommandListener(new FTPCommandListener())
                .build());
        try {
            smoke(ftps);
        } finally {
            Close.close(ftps);
        }
    }

    @Test
    @SneakyThrows
    void smokeSFTP() {
        UnifiedFTP sftp = FTPFactory.buildLoggedInFTP(
                FTPConfig.builder(HOST, 22, USERNAME, PASSWORD, FTPType.SFTP).build());
        try {
            smoke(sftp);
        } finally {
            Close.close(sftp);
        }
    }

    /**
     * 只读回环冒烟：ls → cd → fileInfo → 下载内容大小与 fileInfo 一致
     */
    static void smoke(UnifiedFTP ftp) throws Exception {
        assertTrue(ftp.isConnected(), "客户端未连接");
        assertFalse(ftp.ls("/", null).isEmpty(), "根目录列表为空");
        assertTrue(ftp.cd("/pub/example"), "cd /pub/example 失败");

        String filePath = "/pub/example/KeyGeneratorSmall.png";
        FTPFileInfo info = ftp.fileInfo(filePath);
        assertNotNull(info, "远端文件不存在：" + filePath);

        try (InputStream in = ftp.down(filePath)) {
            byte[] bytes = IOUtils.toByteArray(in);
            assertEquals(info.getFileSize(), bytes.length, "下载内容大小与 fileInfo 不一致");
        }
    }
}
