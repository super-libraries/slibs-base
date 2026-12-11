package cn.slibs.base.ftp;

import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPFileType;
import cn.slibs.base.ftp.client.BaseFTP;
import cn.slibs.base.ftp.client.FTP;
import cn.slibs.base.ftp.client.SFTP;
import cn.slibs.base.misc.Const;
import cn.slibs.base.utils.FilesUtils;
import com.iofairy.except.GeneralException;
import com.iofairy.falcon.fs.FilePath;
import com.iofairy.falcon.fs.PathInfo;
import com.iofairy.lambda.RT0;
import com.iofairy.tcf.Close;
import com.iofairy.tcf.Try;
import com.jcraft.jsch.ChannelSftp;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ftp.FTPClient;

import java.io.*;

import static cn.slibs.base.ftp.base.FTPFileType.*;
import static com.iofairy.validator.Preconditions.*;

/**
 * FTP高级操作
 *
 * @since 0.3.0
 */
@Slf4j
public class FTPAdvanced {


    /**
     * 断点上传
     *
     * @param localFilePath             本地文件路径
     * @param ftpFilePath               远程FTP/SFTP文件路径
     * @param retryTimes                尝试次数
     * @param deleteWhenExist           如果远程FTP/SFTP文件已经存在，是否删除
     * @param deleteWithSuffixWhenExist 如果远程FTP/SFTP已经存在临时文件，是否删除
     * @param createClientAction        创建FTP/SFTP客户端的方法
     * @return 断点上传是否成功
     * @throws Exception ftp相关操作发生异常
     */
    public static boolean uploadResume(String localFilePath,
                                       String ftpFilePath,
                                       int retryTimes,
                                       boolean deleteWhenExist,
                                       boolean deleteWithSuffixWhenExist,
                                       RT0<UnifiedFTP, Exception> createClientAction) throws Exception {
        return uploadResume(localFilePath, ftpFilePath, retryTimes, deleteWhenExist, deleteWithSuffixWhenExist, Const.ING, Const.FAIL, createClientAction);
    }

    /**
     * 断点上传
     *
     * @param localFilePath             本地文件路径
     * @param ftpFilePath               远程FTP/SFTP文件路径
     * @param retryTimes                尝试次数
     * @param deleteWhenExist           如果远程FTP/SFTP文件已经存在，是否删除
     * @param deleteWithSuffixWhenExist 如果远程FTP/SFTP已经存在临时文件，是否删除
     * @param createClientAction        创建FTP/SFTP客户端的方法
     * @param ingSuff                   文件传输进行中的后缀名
     * @param failSuff                  文件传输失败的后续名
     * @return 断点上传是否成功
     * @throws Exception ftp相关操作发生异常
     */
    public static boolean uploadResume(String localFilePath,
                                       String ftpFilePath,
                                       int retryTimes,
                                       boolean deleteWhenExist,
                                       boolean deleteWithSuffixWhenExist,
                                       String ingSuff,
                                       String failSuff,
                                       RT0<UnifiedFTP, Exception> createClientAction) throws Exception {
        checkHasBlank(args(localFilePath, ftpFilePath, ingSuff, failSuff), args("localFilePath", "ftpFilePath", "ingSuff", "failSuff"));
        checkNullNPE(createClientAction);
        checkArgument(retryTimes < 0, "retryTimes不能小于0！");

        // 本地文件是否存在判断
        File localFile = new File(localFilePath);

        UnifiedFTP unifiedFTP = null;
        String ingFtpPath = ftpFilePath + ingSuff;
        String failFtpPath = ftpFilePath + failSuff;

        int deleteTryTimes = 3;     // 尝试删除文件次数
        Exception deleteException = null;

        /*
         1、续传前检查。检查文件是否存在，检查是否需要删除
         如果不删除，将 ftpFilePath 或 failFtpPath 重命名为 ingFtpPath
         */
        for (int i = 0; i < deleteTryTimes; i++) {
            try {
                unifiedFTP = createClientAction.$();
                String serverInfo = unifiedFTP.getFTPConfig().getServerInfo();

                /* 校验本地文件是否存在 */
                checkState(!localFile.exists() || localFile.isDirectory(), BaseFTP.MESSAGE_TEMPLATE, serverInfo, localFilePath, "待上传的本地文件不存在！");

                if (deleteWithSuffixWhenExist) {
                    boolean delete1 = unifiedFTP.delete(ingFtpPath);
                    boolean delete2 = unifiedFTP.delete(failFtpPath);
                    checkState(!delete1, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "ftp临时文件删除失败！");
                    checkState(!delete2, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failFtpPath, "ftp临时文件删除失败！");

                }

                if (deleteWhenExist) {
                    boolean delete = unifiedFTP.delete(ftpFilePath);
                    checkState(!delete, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "ftp文件删除失败！");
                }

                /*
                 三种后缀名文件检查，只能存在一个，多于一个则抛异常！存在文件夹也抛异常
                 */
                FTPFileType ftpFileType = unifiedFTP.fileType(ftpFilePath);
                checkState(ftpFileType == DIR, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "续传时，ftp文件类型不能是文件夹！");
                FTPFileType ingFileType = unifiedFTP.fileType(ingFtpPath);
                checkState(ingFileType == DIR, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "续传时，ftp文件类型不能是文件夹！");
                FTPFileType failFileType = unifiedFTP.fileType(failFtpPath);
                checkState(failFileType == DIR, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failFtpPath, "续传时，ftp文件类型不能是文件夹！");

                int count = (ftpFileType == NON_EXIST ? 0 : 1) + (ingFileType == NON_EXIST ? 0 : 1) + (failFileType == NON_EXIST ? 0 : 1);
                checkState(count > 1, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "ftp文件后缀冲突。存在相同名称多个不同后缀的文件！");

                /*
                 将存在的文件重命名为 .ing 后缀
                 */
                if (ftpFileType != NON_EXIST) {
                    boolean rename = unifiedFTP.rename(ftpFilePath, ingFtpPath);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "ftp文件重命名" + ingSuff + "失败！");
                } else if (failFileType != NON_EXIST) {
                    boolean rename = unifiedFTP.rename(failFtpPath, ingFtpPath);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failFtpPath, "ftp文件重命名" + ingSuff + "失败！");
                }

                FTPFileInfo ingInfo = unifiedFTP.fileInfo(ingFtpPath);
                if (ingInfo != null && ingInfo.getFtpFileType() == FILE) {
                    /* 本地文件大小与FTP服务器文件大小一致，直接返回成功 */
                    if (ingInfo.getFileSize() == localFile.length()) {
                        boolean rename = unifiedFTP.rename(ingFtpPath, ftpFilePath);
                        checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "ftp文件去除后缀名" + ingSuff + "失败！");
                        return true;
                    }
                }

                break;
            } catch (Exception e) {
                deleteException = e;
            } finally {
                Close.close(unifiedFTP);
            }
        }

        if (deleteException != null) throw deleteException;     // 删除出现异常


        /*
         2、续传文件
         retryTimes 为重试次数，加上 原来的一次，所以设置等于 0 时，还会跑一次
         */
        boolean success = false;
        while ((retryTimes--) >= 0 && !success) {
            FileInputStream inputStream = null;
            String serverInfo = "";
            try {
                unifiedFTP = createClientAction.$();
                serverInfo = unifiedFTP.getFTPConfig().getServerInfo();

                /*
                 如果存在 .fail 文件重命令为 .ing 文件
                 如果不存在，说明上一轮的传输时，.ing 未命名为 .fail，则不用修改 或 不存在文件
                 */
                FTPFileType ftpFileType = unifiedFTP.fileType(failFtpPath);
                if (ftpFileType == FILE) {
                    boolean rename = unifiedFTP.rename(failFtpPath, ingFtpPath);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failFtpPath, "ftp文件重命名" + ingSuff + "失败！");
                }

                // ftp上创建父路径
                PathInfo ftpPathInfo = FilePath.info(ingFtpPath);
                checkArgument(ftpPathInfo == null || !ftpPathInfo.isHasRoot(), BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "不是合法的“绝对路径”！");
                boolean mkdirs = unifiedFTP.mkDirs(ftpPathInfo.getParentPath());
                checkState(!mkdirs, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "创建此文件的父目录失败！");

                long ftpFileSize = 0;           // ftp文件大小

                // ftp文件是否存在判断
                FTPFileInfo ingInfo = unifiedFTP.fileInfo(ingFtpPath);
                if (ingInfo != null && ingInfo.getFtpFileType() == FILE) {
                    ftpFileSize = ingInfo.getFileSize();
                }

                /* 远端续传文件大于本地文件时，说明 .ing 是陈旧残留，删除后从头上传 */
                if (ftpFileSize > localFile.length()) {
                    boolean deleted = unifiedFTP.delete(ingFtpPath);
                    checkState(!deleted, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "续传文件大于本地文件，删除失败！");
                    log.warn("{} >>> \"{}\"---远端续传文件({}B)大于本地文件({}B)，删除后从头上传", serverInfo, ingFtpPath, ftpFileSize, localFile.length());
                    ftpFileSize = 0;
                }

                inputStream = new FileInputStream(localFilePath);

                if (unifiedFTP instanceof FTP) {
                    FTP ftp = (FTP) unifiedFTP;
                    FTPClient ftpClient = (FTPClient) ftp.getRawClient();
                    try {
                        /* APPE(即：APPEND) 命令天然从远端文件末尾追加（服务器的行为），无需 REST(即：RESTART)；本地流跳过已传输部分即可 */
                        // ftpClient.setRestartOffset(ftpFileSize); // 上传无需指定，自动末尾追加，下载才需要指定
                        long skipped = inputStream.skip(ftpFileSize);
                        if (ftpFileSize < localFile.length() && skipped != ftpFileSize) {
                            throw new IllegalStateException("本地文件流跳过续传偏移量失败：期望" + ftpFileSize + "，实际" + skipped);
                        }
                        boolean appendFileSuccess = ftpClient.appendFile(((BaseFTP) unifiedFTP).encodeD2C(ingFtpPath), inputStream);
                        checkState(!appendFileSuccess, "ftp追加内容失败！");
                        /* 上传完成后校验远端大小与本地一致，防止伪成功 */
                        FTPFileInfo finalInfo = unifiedFTP.fileInfo(ingFtpPath);
                        checkState(finalInfo == null || finalInfo.getFtpFileType() != FILE || finalInfo.getFileSize() != localFile.length(),
                                BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "上传后远端文件大小与本地不一致！");
                    } catch (Exception e) {
                        unifiedFTP.rename(ingFtpPath, failFtpPath);
                        throw new GeneralException(e, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "上传失败！");
                    }
                } else {
                    SFTP sftp = (SFTP) unifiedFTP;
                    ChannelSftp sftpClient = (ChannelSftp) sftp.getRawClient();
                    // inputStream.skip(ftpFileSize);   // 内部已经实现跳过操作
                    try {
                        sftpClient.put(inputStream, ingFtpPath, ChannelSftp.RESUME);
                        /* 上传完成后校验远端大小与本地一致，防止伪成功 */
                        FTPFileInfo finalInfo = unifiedFTP.fileInfo(ingFtpPath);
                        checkState(finalInfo == null || finalInfo.getFtpFileType() != FILE || finalInfo.getFileSize() != localFile.length(),
                                BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "上传后远端文件大小与本地不一致！");
                    } catch (Exception e) {
                        unifiedFTP.rename(ingFtpPath, failFtpPath);
                        throw new GeneralException(e, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "上传失败！");
                    }
                }
                boolean rename = unifiedFTP.rename(ingFtpPath, ftpFilePath);
                checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingFtpPath, "ftp文件去除后缀名" + ingSuff + "失败！");

                success = true;
            } catch (Exception e) {
                Try.sleep(5000);
                log.warn("{} >>> \"{}\"---上传文件到FTP失败，正在尝试续传，剩余续传次数：{}", serverInfo, localFilePath, (retryTimes + 1));
                if (retryTimes < 0) {
                    throw e;
                }
            } finally {
                Close.close(inputStream);
                Close.close(unifiedFTP);
            }
        }

        return success;
    }

    /**
     * 断点下载
     *
     * @param ftpFilePath               远程FTP/SFTP文件路径
     * @param localFilePath             本地文件路径
     * @param retryTimes                尝试次数
     * @param deleteWhenExist           如果远程FTP/SFTP文件已经存在，是否删除
     * @param deleteWithSuffixWhenExist 如果远程FTP/SFTP已经存在临时文件，是否删除
     * @param createClientAction        创建FTP/SFTP客户端的方法
     * @return 断点下载是否成功
     * @throws Exception ftp相关操作发生异常
     */
    public static boolean downResume(String ftpFilePath,
                                     String localFilePath,
                                     int retryTimes,
                                     boolean deleteWhenExist,
                                     boolean deleteWithSuffixWhenExist,
                                     RT0<UnifiedFTP, Exception> createClientAction) throws Exception {
        return downResume(ftpFilePath, localFilePath, retryTimes, deleteWhenExist, deleteWithSuffixWhenExist, Const.ING, Const.FAIL, createClientAction);
    }

    /**
     * 断点下载
     *
     * @param ftpFilePath               远程FTP/SFTP文件路径
     * @param localFilePath             本地文件路径
     * @param retryTimes                尝试次数
     * @param deleteWhenExist           如果本地文件已经存在，是否删除
     * @param deleteWithSuffixWhenExist 如果本地已经存在临时文件，是否删除
     * @param ingSuff                   文件传输进行中的后缀名
     * @param failSuff                  文件传输失败的后续名
     * @param createClientAction        创建FTP/SFTP客户端的方法
     * @return 断点下载是否成功
     * @throws Exception ftp相关操作发生异常
     */
    public static boolean downResume(String ftpFilePath,
                                     String localFilePath,
                                     int retryTimes,
                                     boolean deleteWhenExist,
                                     boolean deleteWithSuffixWhenExist,
                                     String ingSuff,
                                     String failSuff,
                                     RT0<UnifiedFTP, Exception> createClientAction) throws Exception {
        checkHasBlank(args(ftpFilePath, localFilePath, ingSuff, failSuff), args("ftpFilePath", "localFilePath", "ingSuff", "failSuff"));
        checkNullNPE(createClientAction);
        checkArgument(retryTimes < 0, "retryTimes不能小于0！");

        UnifiedFTP unifiedFTP = null;

        String ingLocalPath = localFilePath + ingSuff;
        String failLocalPath = localFilePath + failSuff;

        File localFile = new File(localFilePath);
        File failFile = new File(failLocalPath);
        File ingFile = new File(ingLocalPath);

        int deleteTryTimes = 3;     // 尝试删除文件次数
        Exception deleteException = null;

        /*
         1、续传前检查。检查文件是否存在，检查是否需要删除
         如果不删除，将 localFilePath 或 failLocalPath 重命名为 ingLocalPath
         */
        for (int i = 0; i < deleteTryTimes; i++) {
            try {
                unifiedFTP = createClientAction.$();
                String serverInfo = unifiedFTP.getFTPConfig().getServerInfo();

                FTPFileInfo ftpFileInfo = unifiedFTP.fileInfo(ftpFilePath);
                /* 校验FTP文件是否存在 */
                checkArgument(ftpFileInfo == null || ftpFileInfo.getFtpFileType() != FILE, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "ftp文件不存在或不是文件类型！");

                if (deleteWithSuffixWhenExist) {
                    boolean delete1 = FilesUtils.delete(ingLocalPath);
                    boolean delete2 = FilesUtils.delete(failLocalPath);
                    checkState(!delete1, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingLocalPath, "本地临时文件删除失败！");
                    checkState(!delete2, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failLocalPath, "本地临时文件删除失败！");
                }

                if (deleteWhenExist) {
                    boolean delete = FilesUtils.delete(localFilePath);
                    checkState(!delete, BaseFTP.MESSAGE_TEMPLATE, serverInfo, localFilePath, "本地文件删除失败！");
                }

                /*
                 三种后缀名文件检查，只能存在一个，多于一个则抛异常！存在文件夹也抛异常
                 */
                checkState(localFile.isDirectory(), BaseFTP.MESSAGE_TEMPLATE, serverInfo, localFilePath, "续传时，本地文件类型不能是文件夹！");
                checkState(ingFile.isDirectory(), BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingLocalPath, "续传时，本地文件类型不能是文件夹！");
                checkState(failFile.isDirectory(), BaseFTP.MESSAGE_TEMPLATE, serverInfo, failLocalPath, "续传时，本地文件类型不能是文件夹！");

                int count = (localFile.exists() ? 1 : 0) + (ingFile.exists() ? 1 : 0) + (failFile.exists() ? 1 : 0);
                checkState(count > 1, BaseFTP.MESSAGE_TEMPLATE, serverInfo, localFilePath, "本地文件后缀冲突。存在相同名称多个不同后缀的文件！");

                /*
                 将存在的文件重命名为 .ing 后缀
                 */
                if (localFile.exists()) {
                    boolean rename = localFile.renameTo(ingFile);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, localFilePath, "本地文件重命名" + ingSuff + "失败！");
                } else if (failFile.exists()) {
                    boolean rename = failFile.renameTo(ingFile);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failLocalPath, "本地文件重命名" + ingSuff + "失败！");
                }

                if (ingFile.exists()) {
                    /* 本地文件大小与FTP服务器文件大小一致，直接返回成功 */
                    if (ftpFileInfo.getFileSize() == ingFile.length()) {
                        boolean rename = ingFile.renameTo(localFile);
                        checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingLocalPath, "本地文件去除后缀名" + ingSuff + "失败！");
                        return true;
                    }
                }

                break;
            } catch (Exception e) {
                deleteException = e;
            } finally {
                Close.close(unifiedFTP);
            }
        }

        if (deleteException != null) throw deleteException;     // 删除出现异常


        /*
         2、续传文件
         retryTimes 为重试次数，加上 原来的一次，所以设置等于 0 时，还会跑一次
         */
        boolean success = false;
        while ((retryTimes--) >= 0 && !success) {
            OutputStream outputStream = null;
            String serverInfo = "";
            try {
                unifiedFTP = createClientAction.$();
                serverInfo = unifiedFTP.getFTPConfig().getServerInfo();

                /*
                 如果存在 .fail 文件重命令为 .ing 文件
                 如果不存在，说明上一轮的传输时，.ing 未命名为 .fail，则不用修改 或 不存在文件
                 */
                if (failFile.exists() && failFile.isFile()) {
                    boolean rename = failFile.renameTo(ingFile);
                    checkState(!rename, BaseFTP.MESSAGE_TEMPLATE, serverInfo, failLocalPath, "本地文件重命名" + ingSuff + "失败！");
                }

                FilesUtils.mkParentDirs(ingFile);

                long localLength = 0;           // 本地已下载字节数

                if (ingFile.exists()) {
                    localLength = ingFile.length();
                }

                /* 本地续传文件大于远端文件时，说明本地 .ing 是陈旧残留，删除后从头下载 */
                FTPFileInfo remoteInfo = unifiedFTP.fileInfo(ftpFilePath);
                long remoteSize = (remoteInfo != null && remoteInfo.getFtpFileType() == FILE) ? remoteInfo.getFileSize() : -1;
                if (remoteSize != -1 && localLength > remoteSize) {
                    boolean deleted = FilesUtils.delete(ingLocalPath);
                    checkState(!deleted, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingLocalPath, "续传文件大于远端文件，删除失败！");
                    log.warn("{} >>> \"{}\"---本地续传文件({}B)大于远端文件({}B)，删除后从头下载", serverInfo, ingLocalPath, localLength, remoteSize);
                    localLength = 0;
                }

                outputStream = new FileOutputStream(ingLocalPath, true);

                if (unifiedFTP instanceof FTP) {
                    FTP ftp = (FTP) unifiedFTP;
                    FTPClient ftpClient = (FTPClient) ftp.getRawClient();
                    ftpClient.setRestartOffset(localLength);
                    try {
                        boolean downSuccess = ftpClient.retrieveFile(((BaseFTP) unifiedFTP).encodeD2C(ftpFilePath), outputStream);
                        checkState(!downSuccess, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载文件失败！");
                    } catch (Exception e) {
                        Close.close(outputStream);
                        if (!ingFile.renameTo(new File(failLocalPath))) {
                            log.warn("{} >>> \"{}\"---本地续传文件重命名{}失败，下一轮将直接续用{}文件", serverInfo, ingLocalPath, failSuff, ingSuff);
                        }

                        throw new GeneralException(e, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载失败！");
                    }
                } else {
                    SFTP sftp = (SFTP) unifiedFTP;
                    ChannelSftp sftpClient = (ChannelSftp) sftp.getRawClient();
                    try {
                        sftpClient.get(ftpFilePath, outputStream, null, ChannelSftp.RESUME, localLength);
                    } catch (Exception e) {
                        Close.close(outputStream);
                        if (!ingFile.renameTo(failFile)) {
                            log.warn("{} >>> \"{}\"---本地续传文件重命名{}失败，下一轮将直接续用{}文件", serverInfo, ingLocalPath, failSuff, ingSuff);
                        }

                        throw new GeneralException(e, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载失败！");
                    }
                }

                /* 下载完成后校验本地大小与远端一致，防止伪成功 */
                FTPFileInfo finalRemoteInfo = unifiedFTP.fileInfo(ftpFilePath);
                checkState(finalRemoteInfo == null || finalRemoteInfo.getFtpFileType() != FILE || finalRemoteInfo.getFileSize() != ingFile.length(),
                        BaseFTP.MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载后本地文件大小与远端不一致！");

                success = true;
            } catch (Exception e) {
                Try.sleep(5000);
                log.warn("{} >>> \"{}\"---下载文件到本地失败，正在尝试续传，剩余续传次数：{}", serverInfo, ftpFilePath, (retryTimes + 1));
                if (retryTimes < 0) {
                    throw e;
                }
            } finally {
                Close.close(outputStream);
                Close.close(unifiedFTP);
                if (success) {
                    boolean renameSuccess = ingFile.renameTo(localFile);
                    checkState(!renameSuccess, BaseFTP.MESSAGE_TEMPLATE, serverInfo, ingLocalPath, "本地文件重命名失败！");
                }
            }
        }

        return success;
    }

}
