package cn.slibs.base.ftp.listener;

import cn.slibs.base.misc.Const;
import cn.slibs.base.utils.StringTool;
import com.iofairy.tcf.Try;
import com.iofairy.top.S;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ProtocolCommandEvent;
import org.apache.commons.net.ProtocolCommandListener;
import org.apache.commons.net.ftp.FTP;

/**
 * FTP命令监听器
 *
 * @since 0.3.0
 */
@Slf4j
public class FTPCommandListener implements ProtocolCommandListener {
    private static final String MARKER_SEND = ">>> ";
    private static final String MARKER_RECEIVE = "<<< ";
    private static final String HIDDEN_MARKER = " *******";
    private static final String CMD_LOGIN = "LOGIN";
    private static final String CMD_USER = "USER";
    private static final String CMD_PASS = "PASS";

    /**
     * 是否使用日志框架输出。<br>
     * {@code true} 则使用日志框架输出；{@code false} 则使用 {@code System.out (STDOUT)} 输出
     */
    private final boolean useLogger;
    private final String displayEncoding;       // FTP客户端显示使用编码
    private final String controlEncoding;       // FTP服务器采用编码
    private final boolean isPrintLogin;         // 是否打印登录信息

    public FTPCommandListener() {
        this(false, null, null, false);
    }

    public FTPCommandListener(boolean useLogger) {
        this(useLogger, null, null, false);
    }

    public FTPCommandListener(boolean useLogger, String displayEncoding, String controlEncoding) {
        this(useLogger, displayEncoding, controlEncoding, false);
    }

    public FTPCommandListener(boolean useLogger, String displayEncoding, String controlEncoding, boolean isPrintLogin) {
        this.useLogger = useLogger;
        this.displayEncoding = S.isBlank(displayEncoding) ? Const.GBK : displayEncoding;
        this.controlEncoding = S.isBlank(controlEncoding) ? FTP.DEFAULT_CONTROL_ENCODING : controlEncoding;
        this.isPrintLogin = isPrintLogin;
    }

    @Override
    public void protocolCommandSent(ProtocolCommandEvent e) {
        String msg = Try.tcf(() -> encodeC2D(getMessage(e)), "", false);

        if (useLogger) {
            if (log.isDebugEnabled()) {
                debug(MARKER_SEND + msg);
            }
        } else {
            System.out.println(MARKER_SEND + msg);
        }
    }

    @Override
    public void protocolReplyReceived(ProtocolCommandEvent e) {
        String msg = Try.tcf(() -> encodeC2D(e.getMessage().trim()), "", false);

        if (useLogger) {
            if (log.isDebugEnabled()) {
                debug(MARKER_RECEIVE + msg);
            }
        } else {
            System.out.println(MARKER_RECEIVE + msg);
        }
    }


    public static void debug(String format, Object... arguments) {
        log.debug(format, arguments);
    }


    private String getMessage(ProtocolCommandEvent e) {
        String msg = Try.tcf(() -> e.getMessage().trim(), "", false);
        String cmd = Try.tcf(() -> e.getCommand().trim(), "", false);

        if (!isPrintLogin) {
            if (CMD_PASS.equals(cmd)/* || CMD_USER.equals(cmd)*/) {     // 用户或密码相关命令
                return cmd + HIDDEN_MARKER;
            } else {
                if (CMD_LOGIN.equals(cmd)) {        // 登录命令
                    msg = msg.substring(0, msg.indexOf(CMD_LOGIN) + CMD_LOGIN.length());
                    return msg + HIDDEN_MARKER;
                }
            }
        }
        return msg;
    }

    private String encodeC2D(String message) {
        // 仅当控制通道按 ISO-8859-1 解码（字节透明）时，才需要还原成显示编码；
        // 若 connect 前已将控制通道编码设为真实编码（如 GBK/UTF-8），消息已被正确解码，无需再转换
        if (FTP.DEFAULT_CONTROL_ENCODING.equalsIgnoreCase(controlEncoding)) {
            return StringTool.convertEncode(message, controlEncoding, displayEncoding);
        }
        return message;
    }

}