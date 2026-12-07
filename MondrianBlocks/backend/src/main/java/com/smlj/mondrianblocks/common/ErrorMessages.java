package com.smlj.mondrianblocks.common;

public final class ErrorMessages {

    private ErrorMessages() {
    }

    /**
     * 取最内层异常的 message：MyBatis/JDBC 会把真实原因包在多层里，
     * 最外层通常是模板化的“Error querying database”，对内层才是用户需要的。
     */
    public static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        if (msg == null || msg.isBlank()) {
            msg = cur.getClass().getSimpleName();
        }
        // 服务器 locale 与客户端编码不一致时，PostgreSQL 的中文提示会变成 U+FFFD；
        // 此时只保留 ASCII 片段（host/user/database/pg_hba.conf 等关键信息都在里面）
        if (msg.indexOf('\uFFFD') >= 0) {
            msg = msg.replaceAll("[^\\x20-\\x7E]+", " ").replaceAll("\\s{2,}", " ").trim();
            if (msg.isEmpty()) {
                msg = "服务器返回了无法解码的错误信息，请检查 postgresql.conf 的 lc_messages 设置";
            }
        }
        return msg.length() > 400 ? msg.substring(0, 400) + "..." : msg;
    }
}
