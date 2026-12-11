package cn.slibs.test.ftptest;

import cn.slibs.base.ftp.FTPAdvanced;
import cn.slibs.base.ftp.FTPConfig;
import cn.slibs.base.ftp.FTPFactory;
import cn.slibs.base.ftp.UnifiedFTP;
import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPFileType;
import cn.slibs.base.ftp.base.FTPMode;
import cn.slibs.base.ftp.base.FTPType;
import cn.slibs.base.ftp.client.FTP;
import cn.slibs.base.ftp.client.FTPS;
import cn.slibs.base.ftp.listener.FTPCommandListener;
import com.iofairy.tcf.Close;
import lombok.SneakyThrows;
import org.apache.commons.net.PrintCommandListener;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.util.List;

/**
 * @author GG
 * @version 1.0
 * @date 2026/3/7 11:53
 */
public class FTPSTest extends FTPTestSupport {
    static final String FTP_IP = FTPS_SERVER.host;
    static final int FTP_PORT = FTPS_SERVER.port;
    static final String FTP_USERNAME = FTPS_SERVER.username;
    static final String FTP_PASSWORD = FTPS_SERVER.password;
    static final FTPType FTP_TYPE = FTPType.FTPS;


    static UnifiedFTP unifiedFTP = null;

    @BeforeAll
    @SneakyThrows
    static void buildFTPClient() {
        assumeConfigured(FTPS_SERVER, "FTPS");
        // test.rebex.net 为 UTF-8 编码服务器，客户端发送/解析路径需使用 UTF-8
        FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                .ftpMode(FTPMode.PASV)
                .displayEncoding("UTF-8")
                .isSessionReuse(true)
                .protocolCommandListener(new FTPCommandListener(false, "UTF-8", null))
                .build();
        System.out.println(ftpConfig);
        unifiedFTP = FTPFactory.buildLoggedInFTP(ftpConfig);
    }

    // @BeforeAll
    // @SneakyThrows
    // static void buildImplicitFTPClient() {
    //     FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, 990, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
    //             .ftpMode(FTPMode.PASV)
    //             .isImplicit(true)
    //             .isSessionReuse(true)
    //             .protocolCommandListener(new FTPCommandListener())
    //             .build();
    //     System.out.println(ftpConfig);
    //     unifiedFTP = FTPFactory.buildLoggedInFTP(ftpConfig);
    // }

    @AfterAll
    @SneakyThrows
    static void close() {
        System.out.println("====================   关闭客户端   ====================");
        Close.close(unifiedFTP);
    }

    @Test
    @SneakyThrows
    void testCD() {
        boolean cd = unifiedFTP.cd("/pub/example");
        if (cd) {
            String pwd = unifiedFTP.pwd();
            System.out.println("当前目录：'" + pwd + "'");
            List<FTPFileInfo> ls = unifiedFTP.ls(pwd, null);
            ls.forEach(System.out::println);
        } else {
            System.out.println("cd 失败！");
        }
    }

    @Test
    @SneakyThrows
    void testLS() {
        List<FTPFileInfo> ls = unifiedFTP.ls("/", null);
        ls.forEach(System.out::println);
    }

    @Test
    @SneakyThrows
    void testFileInfo() {
        FTPFileType ftpFileType1 = unifiedFTP.fileType(null);
        FTPFileInfo ftpFileInfo1 = unifiedFTP.fileInfo(null);
        FTPFileType ftpFileType2 = unifiedFTP.fileType("/创建（目录）))");
        FTPFileInfo ftpFileInfo2 = unifiedFTP.fileInfo("/创建（目录）))");
        FTPFileType ftpFileType3 = unifiedFTP.fileType("/创建（目录）))/文本文件测试 - 副本.txt");
        FTPFileInfo ftpFileInfo3 = unifiedFTP.fileInfo("/创建（目录）))/文本文件测试 - 副本.txt");
        FTPFileType ftpFileType4 = unifiedFTP.fileType("/创建（目录）))1");
        FTPFileInfo ftpFileInfo4 = unifiedFTP.fileInfo("/创建（目录）))1");
        System.out.println(ftpFileType1 + " --- " + ftpFileInfo1);
        System.out.println(ftpFileType2 + " --- " + ftpFileInfo2);
        System.out.println(ftpFileType3 + " --- " + ftpFileInfo3);
        System.out.println(ftpFileType4 + " --- " + ftpFileInfo4);

    }

    @Test
    @SneakyThrows
    void testMkDirs() {
        String dirPath = "/测试 1/a/b/测试（2）";
        boolean b = unifiedFTP.mkDirs(dirPath);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dirPath);
        System.out.println(ftpFileInfo);
    }

    @Test
    @SneakyThrows
    void testDelete() {
        String dirPath = "/测试 1/a/b/测试（2）";
        boolean b = unifiedFTP.delete(dirPath);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dirPath);
        System.out.println("删除是否成功：" + b + "---" + ftpFileInfo);
    }

    @Test
    @SneakyThrows
    void testDownMultiFile() {
        long down = unifiedFTP.down("/pub/example/imap-console-client.png", "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\imap-console-client.png");
        System.out.println(down);
        long down1 = unifiedFTP.down("/pub/example/KeyGeneratorSmall.png", "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\KeyGeneratorSmall.png");
        System.out.println(down1);
    }

    @Test
    @SneakyThrows
    void testUpload() {
        String src = "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\文本文件测试 - 副本.txt";
        String dest = "/测试目录/文本文件测试 - 副本.txt";
        unifiedFTP.upload(src, dest);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dest);
        System.out.println(ftpFileInfo);
    }

    @Test
    @SneakyThrows
    void testCopy() {
        boolean copy = unifiedFTP.copy("/创建（目录）))/文本文件测试 - 副本.txt", "/创建（目录）))/新目录/文本文件测试.txt");
        System.out.println(copy);
    }


    @Test
    @SneakyThrows
    void testUploadResume() {
        boolean b = FTPAdvanced.uploadResume(
                "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\断点续传\\zip包测试.zip",
                "/断点续传/zip包测试.zip",
                2,
                false,
                false,
                () -> {
                    FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                            .ftpMode(FTPMode.PASV)
                            .displayEncoding("UTF-8")
                            .protocolCommandListener(new FTPCommandListener(false, "UTF-8", null))
                            // .protocolCommandListener(new PrintCommandListener(new PrintWriter(System.out)))
                            .build();
                    return FTPFactory.buildLoggedInFTP(ftpConfig);
                }

        );
    }

}
