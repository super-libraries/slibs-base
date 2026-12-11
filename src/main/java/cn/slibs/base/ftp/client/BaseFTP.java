package cn.slibs.base.ftp.client;

import cn.slibs.base.ftp.FTPConfig;
import cn.slibs.base.ftp.UnifiedFTP;
import cn.slibs.base.ftp.base.FTPFileFilter;
import cn.slibs.base.ftp.base.FTPFileInfo;
import cn.slibs.base.ftp.base.FTPFileType;
import cn.slibs.base.ftp.base.FTPType;
import cn.slibs.base.misc.Const;
import cn.slibs.base.utils.FilesUtils;
import cn.slibs.base.utils.StringTool;
import com.iofairy.except.GeneralException;
import com.iofairy.falcon.fs.FilePath;
import com.iofairy.falcon.fs.PathInfo;
import com.iofairy.falcon.io.MultiByteArrayInputStream;
import com.iofairy.falcon.io.MultiByteArrayOutputStream;
import com.iofairy.tcf.Close;
import com.iofairy.tcf.Try;
import com.iofairy.top.G;
import com.iofairy.top.S;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPConnectionClosedException;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTPSClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.*;

import static cn.slibs.base.ftp.base.FTPFileType.*;
import static com.iofairy.validator.Preconditions.*;

/**
 * FTP客户端基类
 *
 * @since 0.3.0
 */
@Slf4j
public abstract class BaseFTP implements UnifiedFTP {
    /* FTP配置信息 */
    protected FTPConfig ftpConfig;
    protected String serverInfo;
    /* 各FTP客户端 */
    protected ChannelSftp sftp;
    protected FTPClient ftp;
    protected FTPSClient ftps;
    /* 消息模板 */
    public static final String MESSAGE_TEMPLATE = "${serverInfo} >>> \"${filePath}\"---${message}";
    /* EMS 为 JVM 全局属性（TLS 类首次加载时读取一次，之后修改不再生效），须保证进程内只设置一次且值一致 */
    private static final String EMS_PROPERTY = "jdk.tls.useExtendedMasterSecret";
    private static final Object EMS_LOCK = new Object();
    private static String emsAppliedValue;


    @Override
    public boolean copy(String srcFilePath, String destFilePath, String ingSuff, String failSuff) throws Exception {
        // ftp文件是否存在判断
        FTPFileType srcFileType = fileType(srcFilePath);
        checkArgument(srcFileType == NON_EXIST || srcFileType == DIR, MESSAGE_TEMPLATE, serverInfo, srcFilePath, "此文件不存在或指向一个目录！");
        FTPFileType destFileType = fileType(destFilePath);
        checkArgument(destFileType != NON_EXIST, MESSAGE_TEMPLATE, serverInfo, destFilePath, "已经存在此文件或目录，请先删除再复制！");

        mkParentDirs(destFilePath);
        if (ftpConfig.getFtpType() == FTPType.FTP || ftpConfig.getFtpType() == FTPType.FTPS) {
            /*
             下载文件流时，一定要 ftp.completePendingCommand();
             否则可能导致不可预料的结果，如：destFilePath 不存在，却被判定为存在
             */
            try (InputStream down = down(srcFilePath)) {
                upload(down, destFilePath, ingSuff, failSuff);
            }
        } else {
            MultiByteArrayOutputStream byteOs = new MultiByteArrayOutputStream();
            sftp.get(srcFilePath, byteOs);
            // try (InputStream down = sftp.get(srcFilePath)) {    // 使用此方法，会导致上传的时候卡住
            try (InputStream down = new MultiByteArrayInputStream(byteOs.toByteArrays())) {
                upload(down, destFilePath, ingSuff, failSuff);
            }
        }

        return true;
    }

    @Override
    public boolean completePendingCommand() throws IOException {
        switch (ftpConfig.getFtpType()) {
            case FTP:
                return ftp.completePendingCommand();
            case FTPS:
                return ftps.completePendingCommand();
            default:
                return true;
        }
    }

    /**
     * 获取各种FTP原始客户端。可实现更多定制化的FTP操作。<br>
     * {@link org.apache.commons.net.ftp.FTPClient}
     * 或{@link org.apache.commons.net.ftp.FTPSClient}
     * 或{@link com.jcraft.jsch.ChannelSftp}
     *
     * @return 获取各种FTP原始客户端
     */
    @Override
    public Object getRawClient() {
        switch (ftpConfig.getFtpType()) {
            case FTP:
                return ftp;
            case SFTP:
                return sftp;
            case FTPS:
                return ftps;
            default:
                return null;
        }
    }

    @Override
    public FTPConfig getFTPConfig() {
        return ftpConfig.clone();
    }

    @Override
    public String toString() {
        return serverInfo;
    }




    /*###################################################################################
     ************************************************************************************
     ------------------------------------------------------------------------------------
     ***********************          BaseFTP自己的成员方法          **********************
     ------------------------------------------------------------------------------------
     ************************************************************************************
     ###################################################################################*/

    boolean mkDirs(String dirPath, FTPType ftpType) throws Exception {
        PathInfo pathInfo = FilePath.info(dirPath);

        checkArgument(pathInfo == null || !pathInfo.isHasRoot(), MESSAGE_TEMPLATE, serverInfo, dirPath, "不是合法的文件夹“绝对路径”！");

        dirPath = pathInfo.getFullPath();

        FTPFileType ftpFileType = fileType(dirPath);    // 获取当前路径类型
        if (ftpFileType == NON_EXIST) {
            String[] paths = pathInfo.getPaths();
            if (paths.length > 1) {
                String currentPath = "";
                for (int i = 1; i < paths.length; i++) {
                    currentPath = currentPath + Const.SLASH + paths[i];
                    if (!mkDir(currentPath, 1, ftpType)) {
                        return false;
                    }
                }
                return true;
            } else {
                return true;
            }
        } else return ftpFileType == DIR;
    }

    boolean mkDir(String dirPath, int retryCounts, FTPType ftpType) throws Exception {
        FTPFileType ftpFileType = fileType(dirPath);    // 获取当前路径类型
        if (ftpFileType == NON_EXIST) {
            boolean isMkdir;
            if (ftpType == FTPType.FTP || ftpType == FTPType.FTPS) {
                try {
                    isMkdir = ftp.makeDirectory(encodeD2C(dirPath));
                } catch (Exception e) {
                    log.warn("{} >>> \"{}\"---创建文件夹失败，原因：{}", serverInfo, dirPath, e.getMessage());
                    isMkdir = false;
                }
            } else {
                try {
                    sftp.mkdir(dirPath);    // 如果目录已存在，会报：4: Failure 的异常
                } catch (Exception e) {
                    if ("3: Permission denied".equals(e.getMessage())) {
                        throw e;
                    }
                }

                // 目录存在也会报异常，所以尝试cd一下
                isMkdir = cd(dirPath);
            }

            if (!isMkdir) {
                Try.sleep(50);      // 高并发有可能创建失败，但其实可能由其他线程创建完成，延迟一点时间，再次判断
                boolean cd = cd(dirPath);
                if (!cd && retryCounts > 0) {
                    log.warn("{} >>> \"{}\"---正在尝试重新创建文件夹(retry_mkdir_again)，剩余尝试次数：{}", serverInfo, dirPath, retryCounts);
                    return mkDir(dirPath, retryCounts - 1, ftpType);
                } else {
                    return cd;
                }
            } else {
                return true;
            }
        } else return ftpFileType == DIR;
    }


    long down(String ftpFilePath, String localFilePath, String ingSuff, String failSuff, FTPType ftpType) throws Exception {
        if (S.isBlank(ingSuff)) ingSuff = Const.ING;
        if (S.isBlank(failSuff)) failSuff = Const.FAIL;

        FTPFileType ftpFileType = fileType(ftpFilePath);
        checkArgument(ftpFileType == NON_EXIST, MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载的文件不存在！");

        File file = new File(localFilePath);
        FilesUtils.mkParentDirs(file);

        String ingLocalPath = localFilePath + ingSuff;
        try (OutputStream os = Files.newOutputStream(Paths.get(ingLocalPath))) {
            if (ftpType == FTPType.FTP || ftpType == FTPType.FTPS) {
                ftp.retrieveFile(encodeD2C(ftpFilePath), os);
            } else {
                sftp.get(ftpFilePath, os);
            }
        } catch (Exception e) {
            String failLocalPath = localFilePath + failSuff;
            if (!ingSuff.equals(failSuff)) {
                FilesUtils.rename(ingLocalPath, failLocalPath);
            }
            throw new GeneralException(e, MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "下载失败！");
        }

        /*
         下载完成后，先获取文件信息，因为重命名完成后，有可能文件会被立即处理，出现找不到文件的错误
         */
        long fileSize = FilesUtils.fileSize(ingLocalPath);
        FilesUtils.rename(ingLocalPath, localFilePath);
        return fileSize;
    }

    long upload(String localFilePath, String ftpFilePath, String ingSuff, String failSuff, FTPType ftpType) throws Exception {
        // 本地文件是否存在判断
        File file = new File(localFilePath);
        checkArgument(!file.exists(), MESSAGE_TEMPLATE, serverInfo, localFilePath, "待上传的本地文件不存在！");

        InputStream is = null;
        try {
            is = Files.newInputStream(Paths.get(localFilePath));
            return upload(is, ftpFilePath, ingSuff, failSuff, ftpType);
        } catch (Exception e) {
            throw new GeneralException(e, MESSAGE_TEMPLATE, serverInfo, localFilePath, "上传失败！");
        } finally {
            Close.close(is);
        }
    }

    long upload(InputStream is, String ftpFilePath, String ingSuff, String failSuff, FTPType ftpType) throws Exception {
        if (S.isBlank(ingSuff)) ingSuff = Const.ING;
        if (S.isBlank(failSuff)) failSuff = Const.FAIL;

        // ftp文件是否存在判断
        FTPFileType ftpFileType = fileType(ftpFilePath);

        checkArgument(ftpFileType != NON_EXIST, MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "ftp上此文件或目录已存在，请删除再上传！");

        // ftp上创建父路径
        PathInfo ftpPathInfo = FilePath.info(ftpFilePath);
        checkArgument(ftpPathInfo == null || !ftpPathInfo.isHasRoot(), MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "不是合法的“绝对路径”！");
        boolean mkdirs = mkDirs(ftpPathInfo.getParentPath());
        checkState(!mkdirs, MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "创建此文件的父目录失败！");

        String ingFtpPath = ftpFilePath + ingSuff;
        String failFtpPath = ftpFilePath + failSuff;

        try {
            if (ftpType == FTPType.FTP || ftpType == FTPType.FTPS) {
                ftp.storeFile(encodeD2C(ingFtpPath), is);
            } else {
                sftp.put(is, ingFtpPath);
            }
        } catch (Exception e) {
            Close.close(is);    // 重命名之前先关闭流，否则无法重命名
            if (!ingSuff.equals(failSuff)) {
                rename(ingFtpPath, failFtpPath);
            }

            throw new GeneralException(e, MESSAGE_TEMPLATE, serverInfo, ftpFilePath, "上传失败！");
        }
        Close.close(is);

        /*
         上传完成后，先获取文件信息，因为重命名完成后，有可能文件会被立即处理，出现找不到文件的错误
         */
        FTPFileInfo info = fileInfo(ingFtpPath);
        long fileSize = info.getFileSize();
        boolean rename = rename(ingFtpPath, ftpFilePath);
        if (rename) {
            return fileSize;
        } else {
            return -1;
        }
    }


    boolean delete(final String ftpPath, final FTPType ftpType) throws Exception {
        FTPFileType fileType = fileType(ftpPath);
        if (fileType == null || fileType == NON_EXIST) return true;
        if (fileType == DIR) {
            List<FTPFileInfo> fileInfos = ls(ftpPath, null);
            for (FTPFileInfo fileInfo : fileInfos) {
                final String fileFullPath = fileInfo.getFileFullPath();

                if (fileInfo.getFtpFileType() == DIR) {
                    delete(fileFullPath, ftpType);
                } else {
                    delete(fileFullPath, ftpType, false);
                }
            }
            return delete(ftpPath, ftpType, true);
        } else {
            return delete(ftpPath, ftpType, false);
        }
    }

    boolean delete(final String ftpPath, FTPType ftpType, boolean isDir) throws Exception {
        try {
            if (ftpType == FTPType.FTP || ftpType == FTPType.FTPS) {
                String encodePath = encodeD2C(ftpPath);
                return isDir ? ftp.removeDirectory(encodePath) : ftp.deleteFile(encodePath);
            } else {
                if (isDir) {
                    sftp.rmdir(ftpPath);
                } else {
                    sftp.rm(ftpPath);
                }
                return fileType(ftpPath) == NON_EXIST;
            }
        } catch (Exception e) {
            // 有时候即使报错了，也删除成功了，所以判断是否还存在文件，如果存在，再抛异常
            if (fileType(ftpPath) != NON_EXIST) throw e;

            return true;
        }
    }

    /**
     * 客户端程序使用的编码转换成ftp服务端编码(displayEncoding to controlEncoding)<br>
     * 仅当控制通道为 ISO-8859-1（字节透明）时需要转换；否则 commons-net 会用 controlEncoding
     * 自行编解码，路径应原样发送
     *
     * @param path 待转换编码的路径
     * @return 转换后的路径
     */
    public String encodeD2C(String path) {
        return encodeD2C(path, ftpConfig);
    }

    /**
     * ftp服务端编码转换成客户端程序使用的编码(controlEncoding to displayEncoding)<br>
     * 仅当控制通道为 ISO-8859-1（字节透明）时需要转换；否则服务端返回的内容已被
     * commons-net 按 controlEncoding 正确解码，无需再转换
     *
     * @param path 待转换编码的路径
     * @return 转换后的路径
     */
    public String encodeC2D(String path) {
        return encodeC2D(path, ftpConfig);
    }


    /*###################################################################################
     ************************************************************************************
     ------------------------------------------------------------------------------------
     ***********************            BaseFTP静态方法            ***********************
     ------------------------------------------------------------------------------------
     ************************************************************************************
     ###################################################################################*/


    static FTPClient ftpLogin(FTPConfig ftpConfig) throws Exception {
        FTPClient ftp = null;
        try {
            ftp = new FTPClient();
            ftp.setConnectTimeout(ftpConfig.getConnectTimeout());
            ftp.setDataTimeout(Duration.ofMillis(ftpConfig.getDataTimeout()));
            if (ftpConfig.getDefaultTimeout() != null) {
                ftp.setDefaultTimeout((int) (long) ftpConfig.getDefaultTimeout());
            }
            ftp.setControlEncoding(ftpConfig.getControlEncoding());
            if (ftpConfig.getProtocolCommandListener() != null) {
                ftp.addProtocolCommandListener(ftpConfig.getProtocolCommandListener());
            }
            /*
             发起ftp连接
             */
            ftp.connect(ftpConfig.getIp(), ftpConfig.getPort());

            if (ftpConfig.getSoTimeout() != null) {
                ftp.setSoTimeout((int) (long) ftpConfig.getSoTimeout());
            }

            ftp.login(ftpConfig.getUsername(), ftpConfig.getPassword());
        } catch (Exception e) {
            close(ftp);
            throw new GeneralException(e, "${?}--连接/登录失败：${?}", ftpConfig.getServerInfo(), friendlyMessage(e));
        }

        int reply = ftp.getReplyCode();
        if (!FTPReply.isPositiveCompletion(reply)) {
            close(ftp);
            if (reply == 530) {
                throw new GeneralException("${?}--登录失败：用户名或密码不正确(reply=530)！", ftpConfig.getServerInfo());
            }
            throw new GeneralException("${?}--服务器拒绝登录(reply=${?})，可能连接数超限或服务不可用！", ftpConfig.getServerInfo(), reply);
        }

        try {
            switch (ftpConfig.getFtpMode()) {
                case PORT:
                    ftp.enterLocalActiveMode();
                    break;
                case PASV:
                    ftp.enterLocalPassiveMode();
                    break;
                default:
                    break;
            }

            boolean modeOk = ftp.setFileTransferMode(ftpConfig.getFileTransferMode());
            boolean typeOk = ftp.setFileType(ftpConfig.getFileType());
            if (!modeOk || !typeOk) {
                log.warn("{} >>> 传输模式/类型设置可能未生效(reply={})：fileTransferMode={}, fileType={}",
                        ftpConfig.getServerInfo(), ftp.getReplyCode(), ftpConfig.getFileTransferMode(), ftpConfig.getFileType());
            }
            if (ftpConfig.getControlKeepAliveTimeout() != null) {
                ftp.setControlKeepAliveTimeout(Duration.ofMillis(ftpConfig.getControlKeepAliveTimeout()));
            }
            if (ftpConfig.getControlKeepAliveReplyTimeout() != null) {
                ftp.setControlKeepAliveReplyTimeout(Duration.ofMillis(ftpConfig.getControlKeepAliveReplyTimeout()));
            }

            return ftp;
        } catch (Exception e) {
            close(ftp);
            throw new GeneralException(e, "${?}--登录后初始化失败：${?}", ftpConfig.getServerInfo(), friendlyMessage(e));
        }
    }

    static FTPSClient ftpsLogin(FTPConfig ftpConfig) throws Exception {
        FTPSClient ftps = ftpConfig.getUseFtpsClient();
        try {
            /*
             jdk.tls.useExtendedMasterSecret 设置
             */
            applyUseExtendedMasterSecret(ftpConfig.getUseExtendedMasterSecret());

            if (ftps == null) {
                SSLContext sslContext = ftpConfig.getSslContext();
                String protocol = ftpConfig.getProtocol();
                if (ftpConfig.isSessionReuse()) {
                    ftps = sslContext == null
                            ? new SSLSessionReuseFTPSClient(protocol, ftpConfig.isImplicit())
                            : new SSLSessionReuseFTPSClient(ftpConfig.isImplicit(), sslContext);
                } else {
                    ftps = sslContext == null
                            ? new FTPSClient(protocol, ftpConfig.isImplicit())
                            : new FTPSClient(ftpConfig.isImplicit(), sslContext);
                }
            }

            ftps.setConnectTimeout(ftpConfig.getConnectTimeout());
            ftps.setDataTimeout(Duration.ofMillis(ftpConfig.getDataTimeout()));
            if (ftpConfig.getDefaultTimeout() != null) {
                ftps.setDefaultTimeout((int) (long) ftpConfig.getDefaultTimeout());
            }
            ftps.setControlEncoding(ftpConfig.getControlEncoding());
            if (ftpConfig.getProtocolCommandListener() != null) {
                ftps.addProtocolCommandListener(ftpConfig.getProtocolCommandListener());
            }
            /*
             发起ftps连接
             */
            ftps.connect(ftpConfig.getIp(), ftpConfig.getPort());

            if (ftpConfig.getSoTimeout() != null) {
                ftps.setSoTimeout((int) (long) ftpConfig.getSoTimeout());
            }

            ftps.login(ftpConfig.getUsername(), ftpConfig.getPassword());
        } catch (Exception e) {
            close(ftps);
            throw new GeneralException(e, "${?}--连接/登录失败：${?}", ftpConfig.getServerInfo(), friendlyMessage(e));
        }

        int reply = ftps.getReplyCode();
        if (!FTPReply.isPositiveCompletion(reply)) {
            close(ftps);
            if (reply == 530) {
                throw new GeneralException("${?}--登录失败：用户名或密码不正确(reply=530)！", ftpConfig.getServerInfo());
            }
            throw new GeneralException("${?}--服务器拒绝登录(reply=${?})，可能连接数超限或服务不可用！", ftpConfig.getServerInfo(), reply);
        }

        try {
            ftps.execPBSZ(0); // 设置保护缓冲区大小
            ftps.execPROT("P"); // 设置数据通道保护级别：P=私有（加密）

            switch (ftpConfig.getFtpMode()) {
                case PORT:
                    ftps.enterLocalActiveMode();
                    break;
                case PASV:
                    ftps.enterLocalPassiveMode();
                    break;
                default:
                    break;
            }

            boolean modeOk = ftps.setFileTransferMode(ftpConfig.getFileTransferMode());
            boolean typeOk = ftps.setFileType(ftpConfig.getFileType());
            if (!modeOk || !typeOk) {
                log.warn("{} >>> 传输模式/类型设置可能未生效(reply={})：fileTransferMode={}, fileType={}",
                        ftpConfig.getServerInfo(), ftps.getReplyCode(), ftpConfig.getFileTransferMode(), ftpConfig.getFileType());
            }
            if (ftpConfig.getControlKeepAliveTimeout() != null) {
                ftps.setControlKeepAliveTimeout(Duration.ofMillis(ftpConfig.getControlKeepAliveTimeout()));
            }
            if (ftpConfig.getControlKeepAliveReplyTimeout() != null) {
                ftps.setControlKeepAliveReplyTimeout(Duration.ofMillis(ftpConfig.getControlKeepAliveReplyTimeout()));
            }

            return ftps;
        } catch (Exception e) {
            close(ftps);
            throw new GeneralException(e, "${?}--登录后初始化失败：${?}", ftpConfig.getServerInfo(), friendlyMessage(e));
        }
    }

    static ChannelSftp sftpLogin(FTPConfig ftpConfig) throws Exception {
        Session session = null;
        ChannelSftp sftp = null;
        try {
            JSch jsch = new JSch();
            session = jsch.getSession(ftpConfig.getUsername(), ftpConfig.getIp(), ftpConfig.getPort());
            session.setPassword(ftpConfig.getPassword());
            Properties sshConfig = new Properties();
            sshConfig.put("StrictHostKeyChecking", "no");
            session.setConfig(sshConfig);
            // 设置超时时间
            session.setTimeout(ftpConfig.getTimeout());
            session.connect(ftpConfig.getSessionTimeout());
            sftp = (ChannelSftp) session.openChannel("sftp");
            sftp.connect(ftpConfig.getSftpConnectTimeout());

            return sftp;
        } catch (Exception e) {
            try {
                session.disconnect();
            } catch (Exception e1) {
            }
            close(sftp);
            throw new GeneralException(e, "${?}--SFTP 连接/登录失败：${?}", ftpConfig.getServerInfo(), friendlyMessage(e));
        }
    }

    static FTPFileType fileType(FTPClient ftp, String path, FTPConfig ftpConfig) throws Exception {
        FTPFileInfo ftpFileInfo = fileInfo(ftp, path, ftpConfig);
        return ftpFileInfo == null ? NON_EXIST : ftpFileInfo.getFtpFileType();
    }

    static FTPFileType fileType(ChannelSftp sftp, String path) {
        try {
            SftpATTRS sftpATTRS = sftp.lstat(path);
            return sftpATTRS.isDir() ? DIR : (sftpATTRS.isLink() ? SYMBOLIC_LINK : FILE);
        } catch (Exception e) {
            String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            String stackTrace = G.stackTrace(e);
            String string = e.toString() == null ? "" : e.toString().toLowerCase();
            if (message.contains("no such file")
                    || (string.startsWith("2: " + FilePath.path(path.toLowerCase())) && stackTrace.contains("com.jcraft.jsch.ChannelSftp.throwStatusError"))) {
                return NON_EXIST;
            }

            throw new GeneralException(e);
        }
    }


    static FTPFileInfo fileInfo(ChannelSftp sftp, String path) throws Exception {
        PathInfo pathInfo = FilePath.info(path);
        if (pathInfo == null) return null;

        String fullPath = pathInfo.getFullPath();
        String fileName = pathInfo.getFileName().name;
        String parentPath = pathInfo.getParentPath();

        try {
            SftpATTRS sftpATTRS = sftp.lstat(fullPath);

            Date modifyTime = new Date((long) sftpATTRS.getMTime() * 1000L);
            return new FTPFileInfo(parentPath, fileName, sftpATTRS.isDir() ? -1 : sftpATTRS.getSize(),
                    modifyTime, sftpATTRS.isDir() ? DIR : (sftpATTRS.isLink() ? SYMBOLIC_LINK : FILE));
        } catch (Exception e) {
            if (e.getMessage().equalsIgnoreCase("no such file")) {
                return null;
            }

            throw new GeneralException(e);
        }
    }

    static FTPFileInfo fileInfo(FTPClient ftp, String path, FTPConfig ftpConfig) throws Exception {
        PathInfo pathInfo = FilePath.info(path);
        if (pathInfo == null || !pathInfo.isHasRoot()) return null;

        String fullPath = pathInfo.getFullPath();
        String fileName = pathInfo.getFileName().name;
        String parentPath = pathInfo.getParentPath();

        String encodeFullPath = encodeD2C(fullPath, ftpConfig);
        String encodeParentPath = encodeD2C(parentPath, ftpConfig);

        boolean cd = ftp.changeWorkingDirectory(encodeFullPath);

        if (cd) {   // 是文件夹
            FTPFile ftpFile = ftp.mlistFile(encodeFullPath);
            if (ftpFile == null) {
                if (fullPath.equals(FilePath.ROOT))
                    return new FTPFileInfo(parentPath, fileName, -1, null, DIR);

                FTPFile[] ftpFiles = ftp.listFiles(encodeParentPath);
                for (FTPFile ftpFile1 : ftpFiles) {
                    String ftpFileName = encodeC2D(ftpFile1.getName(), ftpConfig);
                    if (ftpFileName.equals(fileName)) {
                        return new FTPFileInfo(parentPath, fileName, -1, getDate(ftpFile1.getTimestamp()), DIR);
                    }
                }
                return new FTPFileInfo(parentPath, fileName, -1, null, DIR);
            } else {
                return new FTPFileInfo(parentPath, fileName, -1, getDate(ftpFile.getTimestamp()), DIR);
            }
        } else {    // 可能是文件或不存在
            FTPFile ftpFile = ftp.mlistFile(encodeFullPath);
            if (ftpFile == null) {
                FTPFile[] ftpFiles = ftp.listFiles(encodeFullPath);
                if (ftpFiles.length == 1) {
                    FTPFile ftpFile1 = ftpFiles[0];
                    return new FTPFileInfo(parentPath, fileName, ftpFile1.getSize(), getDate(ftpFile1.getTimestamp()), ftpFile1.isFile() ? FILE : SYMBOLIC_LINK);
                } else {
                    // 如果文件中存在一些特殊字符如：英文括号()，会导致 listFiles指定文件时，无法获取文件的Bug
                    FTPFile[] ftpFilesInDir = ftp.mlistDir(encodeParentPath);
                    if (G.isEmpty(ftpFilesInDir)) {
                        ftpFilesInDir = ftp.listFiles(encodeParentPath);
                    }

                    if (!G.isEmpty(ftpFilesInDir)) {
                        for (FTPFile ftpFile2 : ftpFilesInDir) {
                            String ftpFileName = encodeC2D(ftpFile2.getName(), ftpConfig);
                            if (ftpFileName.equals(fileName)) {
                                return new FTPFileInfo(parentPath, fileName, ftpFile2.getSize(), getDate(ftpFile2.getTimestamp()), ftpFile2.isFile() ? FILE : SYMBOLIC_LINK);
                            }
                        }
                    }
                }
            } else {
                return new FTPFileInfo(parentPath, fileName, ftpFile.getSize(), getDate(ftpFile.getTimestamp()), ftpFile.isFile() ? FILE : SYMBOLIC_LINK);
            }
        }

        return null;
    }

    /**
     * 递归遍历FTP文件夹
     *
     * @param ftpClient      ftp客户端
     * @param path           文件夹路径
     * @param encodePath     编码后的文件夹路径
     * @param recursiveLevel 文件夹递归层数。负数：无限遍历；0：不遍历；正数：遍历层数
     * @param filter         过滤条件
     * @param ftpFileInfos   文件信息列表
     * @param ftpConfig      ftp配置
     * @throws Exception ftp相关操作发生异常
     */
    static void ls(FTPClient ftpClient,
                   String path,
                   String encodePath,
                   int recursiveLevel,
                   FTPFileFilter filter,
                   List<FTPFileInfo> ftpFileInfos,
                   FTPConfig ftpConfig) throws Exception {

        FTPFile[] ftpFiles = ftpClient.mlistDir(encodePath);
        if (G.isEmpty(ftpFiles)) {
            FTPFile[] ftpFiles1 = ftpClient.listFiles(encodePath);
            if (!G.isEmpty(ftpFiles1)) {
                ftpFile2FileInfo(ftpClient, path, recursiveLevel, filter, ftpFileInfos, ftpFiles1, ftpConfig);
            }
        } else {
            ftpFile2FileInfo(ftpClient, path, recursiveLevel, filter, ftpFileInfos, ftpFiles, ftpConfig);
        }
    }

    /**
     * ftp文件对象转FTP文件信息对象
     *
     * @param ftpClient      ftp客户端
     * @param path           文件夹路径
     * @param recursiveLevel 文件夹递归层数。负数：无限遍历；0：不遍历；正数：遍历层数
     * @param filter         过滤条件
     * @param ftpFileInfos   文件信息列表
     * @param ftpFiles       ftp文件列表
     * @param ftpConfig      ftp配置
     * @throws Exception ftp相关操作发生异常
     */
    static void ftpFile2FileInfo(FTPClient ftpClient,
                                 String path,
                                 int recursiveLevel,
                                 FTPFileFilter filter,
                                 List<FTPFileInfo> ftpFileInfos,
                                 FTPFile[] ftpFiles,
                                 FTPConfig ftpConfig) throws Exception {

        for (FTPFile ftpFile : ftpFiles) {
            String ftpFileName = encodeC2D(ftpFile.getName(), ftpConfig);
            Date modifyDate = getDate(ftpFile.getTimestamp());
            boolean isDir = ftpFile.isDirectory();
            FTPFileInfo info = isDir ? new FTPFileInfo(path, ftpFileName, -1, modifyDate, DIR)
                    : new FTPFileInfo(path, ftpFileName, ftpFile.getSize(), modifyDate, ftpFile.isFile() ? FILE : SYMBOLIC_LINK);

            if (filter == null || filter.accept(info)) {
                ftpFileInfos.add(info);
            }

            if (isDir) {
                String fileFullPath = info.getFileFullPath();
                String encodeFileFullPath = encodeD2C(fileFullPath, ftpConfig);
                if (recursiveLevel > 0) {
                    ls(ftpClient, fileFullPath, encodeFileFullPath, recursiveLevel - 1, filter, ftpFileInfos, ftpConfig);
                } else if (recursiveLevel < 0) {
                    ls(ftpClient, fileFullPath, encodeFileFullPath, recursiveLevel, filter, ftpFileInfos, ftpConfig);
                }
            }
        }
    }

    /**
     * 递归遍历SFTP文件夹
     *
     * @param sftpClient     sftp客户端
     * @param path           文件夹路径
     * @param recursiveLevel 文件夹递归层数。负数：无限遍历；0：不遍历；正数：遍历层数
     * @param filter         过滤条件
     * @param ftpFileInfos   文件信息列表
     * @throws Exception ftp相关操作发生异常
     */
    static void ls(ChannelSftp sftpClient,
                   String path,
                   int recursiveLevel,
                   FTPFileFilter filter,
                   List<FTPFileInfo> ftpFileInfos) throws Exception {
        Vector<ChannelSftp.LsEntry> entrys = sftpClient.ls(path);

        for (ChannelSftp.LsEntry entry : entrys) {
            SftpATTRS attrs = entry.getAttrs();
            Date modifyTime = new Date((long) attrs.getMTime() * 1000L);
            boolean isDir = attrs.isDir();
            FTPFileInfo info = new FTPFileInfo(path, entry.getFilename(), isDir ? -1 : attrs.getSize(),
                    modifyTime, isDir ? DIR : (attrs.isLink() ? SYMBOLIC_LINK : FILE));

            String fileName = info.getFileName();
            boolean isDot = fileName.equals(".") || fileName.equals("..");
            if (!isDot) {
                if (filter == null || filter.accept(info)) {
                    ftpFileInfos.add(info);
                }
            }

            if (isDir && !isDot) {
                String fileFullPath = info.getFileFullPath();
                if (recursiveLevel > 0) {
                    ls(sftpClient, fileFullPath, recursiveLevel - 1, filter, ftpFileInfos);
                } else if (recursiveLevel < 0) {
                    ls(sftpClient, fileFullPath, recursiveLevel, filter, ftpFileInfos);
                }
            }

        }
    }

    static Date getDate(Calendar calendar) {
        return calendar == null ? null : calendar.getTime();
    }


    static String encodeD2C(String path, FTPConfig ftpConfig) {
        if (FTP.DEFAULT_CONTROL_ENCODING.equalsIgnoreCase(ftpConfig.getControlEncoding())) {
            return StringTool.convertEncode(path, ftpConfig.getDisplayEncoding(), ftpConfig.getControlEncoding());
        }
        return path;
    }

    static String encodeC2D(String path, FTPConfig ftpConfig) {
        if (FTP.DEFAULT_CONTROL_ENCODING.equalsIgnoreCase(ftpConfig.getControlEncoding())) {
            return StringTool.convertEncode(path, ftpConfig.getControlEncoding(), ftpConfig.getDisplayEncoding());
        }
        return path;
    }

    /**
     * 关闭ftp
     *
     * @param ftp ftp或ftps客户端
     */
    static void close(FTPClient ftp) {
        if (null != ftp && ftp.isConnected()) {
            Try.tcf(() -> ftp.logout(), false);
            Try.tcf(() -> ftp.disconnect(), false);
        }
    }

    /**
     * 关闭sftp
     *
     * @param sftp sftp客户端
     */
    static void close(ChannelSftp sftp) {
        if (sftp != null) {
            final Session session = Try.tcf(() -> sftp.getSession(), false);
            Try.tcf(() -> session.disconnect(), false);
            if (sftp.isConnected()) {
                Try.tcf(() -> sftp.disconnect(), false);
            }
        }
    }


    /**
     * 设置 JVM 全局属性 {@code jdk.tls.useExtendedMasterSecret}。<br>
     * 该属性在 TLS 相关类首次加载时读取一次，之后修改不再生效，因此进程内只在第一次调用时设置：
     * <ul>
     * <li>JVM 启动参数已指定时，以启动参数为准，配置值不同则告警</li>
     * <li>后续调用若与已设置值不一致，告警并忽略</li>
     * <li>更可靠的方式是在 JVM 启动参数中指定 {@code -Djdk.tls.useExtendedMasterSecret=<value>}</li>
     * </ul>
     *
     * @param value {@code true}/{@code false}；{@code null} 则不设置
     */
    static void applyUseExtendedMasterSecret(Boolean value) {
        if (value == null) return;
        String desired = value.toString();
        synchronized (EMS_LOCK) {
            if (emsAppliedValue != null) {
                if (!emsAppliedValue.equalsIgnoreCase(desired)) {
                    log.warn("jdk.tls.useExtendedMasterSecret 已设置为 {}，忽略新值 {}。该属性为 JVM 全局配置" +
                                    "（TLS 类首次加载时读取一次），建议在 JVM 启动参数 -D{}=<value> 中统一指定",
                            emsAppliedValue, desired, EMS_PROPERTY);
                }
                return;
            }

            String existing = System.getProperty(EMS_PROPERTY);
            if (existing != null) {
                if (!existing.equalsIgnoreCase(desired)) {
                    log.warn("JVM 已存在 jdk.tls.useExtendedMasterSecret={}，保留原值并忽略配置值 {}。" +
                            "该属性为 JVM 全局配置，建议在 JVM 启动参数中统一指定", existing, desired);
                }
                emsAppliedValue = existing;
                return;
            }

            System.setProperty(EMS_PROPERTY, desired);
            emsAppliedValue = desired;
            log.info("已设置 jdk.tls.useExtendedMasterSecret={}（JVM 全局配置，进程内首次设置生效；" +
                    "若 JVM 中 TLS 已被使用过，本次设置可能无效）", desired);
        }
    }

    /**
     * 将连接/登录过程中的异常转换为人性化提示。<br>
     * 覆盖高频异常类型；无法识别的不做猜测，原样输出“异常类名: message”摘要
     *
     * @param e 连接/登录过程中捕获的异常
     * @return 人性化的失败原因描述
     */
    static String friendlyMessage(Throwable e) {
        if (e instanceof UnknownHostException) {
            return "无法解析主机名，请检查 IP/域名是否正确";
        }
        if (e instanceof ConnectException) {
            return "端口不通或服务未启动";
        }
        if (e instanceof SocketTimeoutException) {
            return "连接或应答超时（网络不通、防火墙拦截或超时设置过短）";
        }
        if (e instanceof SSLException) {
            return "SSL/TLS 握手失败（协议版本不匹配或证书不受信任）";
        }
        if (e instanceof FTPConnectionClosedException) {
            return "连接被服务器或中间设备关闭";
        }
        if (e instanceof JSchException) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            if (msg.contains("auth fail") || msg.contains("auth cancel")) return "SSH 认证失败，用户名或密码错误";
            if (msg.contains("timeout") || msg.contains("not established")) return "SSH 连接超时";
            if (msg.contains("connection refused")) return "端口不通或服务未启动";
            if (msg.contains("connection is closed by remote host")) return "连接被服务器关闭";
        }
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
    }

}
