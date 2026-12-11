package cn.slibs.test.ftptest;

import cn.slibs.base.ftp.FTPAdvanced;
import cn.slibs.base.ftp.FTPConfig;
import cn.slibs.base.ftp.FTPFactory;
import cn.slibs.base.ftp.UnifiedFTP;
import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPFileType;
import cn.slibs.base.ftp.base.FTPMode;
import cn.slibs.base.ftp.base.FTPType;
import cn.slibs.base.ftp.listener.FTPCommandListener;
import com.iofairy.tcf.Close;
import lombok.SneakyThrows;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * @author GG
 * @version 1.0
 * @date 2026/3/7 11:53
 */
public class FTPTest extends FTPTestSupport {
    static final String FTP_IP = FTP_SERVER.host;
    static final int FTP_PORT = FTP_SERVER.port;
    static final String FTP_USERNAME = FTP_SERVER.username;
    static final String FTP_PASSWORD = FTP_SERVER.password;
    static final FTPType FTP_TYPE = FTPType.FTP;


    static UnifiedFTP unifiedFTP = null;

    @BeforeAll
    @SneakyThrows
    static void buildFTPClient() {
        assumeConfigured(FTP_SERVER, "FTP");
        FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                .ftpMode(FTPMode.PASV)
                .protocolCommandListener(new FTPCommandListener())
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
        boolean cd = unifiedFTP.cd("/创建（目录）))");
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
        String dirPath = "/测试 1/a/";
        boolean b = unifiedFTP.delete(dirPath);
        FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(dirPath);
        System.out.println("删除是否成功：" + b + "---" + ftpFileInfo);
    }

    @Test
    @SneakyThrows
    void testCopy() {
        boolean copy = unifiedFTP.copy("/创建（目录）))/文本文件测试 - 副本.txt", "/创建（目录）))/新目录/文本文件测试.txt");
        System.out.println(copy);
    }

    @Test
    @SneakyThrows
    void testDownMultiFile() {
        long down = unifiedFTP.down("/创建（目录）))/测试目录1/安装包2022.exe", "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\安装包2022.exe");
        System.out.println(down);
        long down1 = unifiedFTP.down("/创建（目录）))/测试目录1/新下载-安装包2019.exe", "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\新下载-安装包2019.exe");
        System.out.println(down1);
    }

    @Test
    @SneakyThrows
    void testUploadMultiFile() {
        long down = unifiedFTP.upload("C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\安装包2022.exe", "/创建（目录）))/上传安装包2022.exe");
        System.out.println(down);
        long down1 = unifiedFTP.upload("C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\新下载-安装包2019.exe", "/创建（目录）))/上传-安装包2019.exe");
        System.out.println(down1);
    }


    @Test
    @SneakyThrows
    void testUploadResume() {
        boolean b = FTPAdvanced.uploadResume(
                "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\断点续传\\zip包测试.zip",
                "/断点续传/zip包测试.zip",
                3,
                false,
                false,
                () -> {
                    FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                            .ftpMode(FTPMode.PASV)
                            .protocolCommandListener(new FTPCommandListener())
                            .build();
                    return FTPFactory.buildLoggedInFTP(ftpConfig);
                }

        );
    }

    @Test
    @SneakyThrows
    void testDownResume() {
        boolean b = FTPAdvanced.downResume(
                "/断点续传/zip包测试.zip",
                "C:\\Users\\GG\\Desktop\\临时文件\\ftp测试\\断点续传\\zip包测试新.zip",
                3,
                false,
                false,
                () -> {
                    FTPConfig ftpConfig = FTPConfig.builder(FTP_IP, FTP_PORT, FTP_USERNAME, FTP_PASSWORD, FTP_TYPE)
                            .ftpMode(FTPMode.PASV)
                            .protocolCommandListener(new FTPCommandListener())
                            .build();
                    return FTPFactory.buildLoggedInFTP(ftpConfig);
                }

        );
    }

}
