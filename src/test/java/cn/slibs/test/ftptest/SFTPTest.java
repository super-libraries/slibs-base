package cn.slibs.test.ftptest;

import cn.slibs.base.ftp.FTPAdvanced;
import cn.slibs.base.ftp.FTPConfig;
import cn.slibs.base.ftp.FTPFactory;
import cn.slibs.base.ftp.UnifiedFTP;
import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPFileType;
import cn.slibs.base.ftp.base.FTPType;
import com.iofairy.tcf.Close;
import lombok.SneakyThrows;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * @author GG
 * @version 1.0
 * @date 2026/3/7 11:53
 */
public class SFTPTest extends FTPTestSupport {
    static final String FTP_IP = SFTP_SERVER.host;
    static final int FTP_PORT = SFTP_SERVER.port;
    static final String FTP_USERNAME = SFTP_SERVER.username;
    static final String FTP_PASSWORD = SFTP_SERVER.password;
    static final FTPType FTP_TYPE = FTPType.SFTP;


    static UnifiedFTP unifiedFTP = null;

    @BeforeAll
    @SneakyThrows
    static void buildFTPClient() {
        assumeConfigured(SFTP_SERVER, "SFTP");
        FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                .build();
        System.out.println(ftpConfig);
        unifiedFTP = FTPFactory.buildLoggedInFTP(ftpConfig);
    }

    @AfterAll
    @SneakyThrows
    static void close() {
        System.out.println("====================   关闭客户端   ====================");
        Close.close(unifiedFTP);
    }

    @Test
    @SneakyThrows
    void testCD() {
        boolean cd = unifiedFTP.cd("/home/sftpuser/测试（目录）");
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
        String dirPath = "/home/sftpuser/测试（目录）/测试 1/a/b/测试（2）";
        // String dirPath = "/home/sftpuser/测试（目录）/测试 2222/a/b/测试（2）";
        boolean b = unifiedFTP.mkDirs(dirPath);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dirPath);
        System.out.println(ftpFileInfo);
    }

    @Test
    @SneakyThrows
    void testDelete() {
        String dirPath = "/home/sftpuser/测试（目录）/测试 1/a/b/测试（2）";
        boolean b = unifiedFTP.delete(dirPath);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dirPath);
        System.out.println("删除是否成功：" + b + "---" + ftpFileInfo);
    }


    @Test
    @SneakyThrows
    void testUpload() {
        String src = "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\文本文件测试 - 副本.txt";
        String dest = "/home/sftpuser/测试（目录）/文本文件测试 - 副本.txt";
        unifiedFTP.upload(src, dest);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dest);
        System.out.println(ftpFileInfo);
    }


    @Test
    @SneakyThrows
    void testCopy() {
        boolean copy = unifiedFTP.copy("/home/sftpuser/测试（目录）/文本文件测试 - 副本.txt",
                "/home/sftpuser/测试（目录）/新目录/文本文件测试.txt");
        System.out.println(copy);
    }


    @Test
    @SneakyThrows
    void testDown() {
        String src = "/home/sftpuser/测试（目录）/文本文件测试 - 副本.txt";
        String dest = "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\sftp\\文本文件测试 - 副本.txt";
        try (InputStream downIs = unifiedFTP.down(src);
             OutputStream os = Files.newOutputStream(Paths.get(dest))) {
            IOUtils.copy(downIs, os);
        }
    }

    @Test
    @SneakyThrows
    void testPermissionDenied() {
        assertThrows(RuntimeException.class, () -> unifiedFTP.mkDirs("/home/sftpuser/rootdir/test"), "3: Permission denied");
    }

    @Test
    @SneakyThrows
    void testUploadResume() {
        boolean b = FTPAdvanced.uploadResume(
                "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\断点续传\\zip包测试.zip",
                "/home/sftpuser/断点续传/zip包测试.zip",
                3,
                false,
                false,
                () -> {
                    FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE).build();
                    return FTPFactory.buildLoggedInFTP(ftpConfig);
                }

        );

    }
}
