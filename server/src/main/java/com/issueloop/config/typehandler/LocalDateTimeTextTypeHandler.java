package com.issueloop.config.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedTypes;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * SQLite TEXT 时间列 ↔ LocalDateTime，格式钉死 'yyyy-MM-dd HH:mm:ss'
 * （与 date('now','localtime') 字典序可比）。解析容忍 'T' 分隔符与毫秒尾。
 */
@MappedTypes(LocalDateTime.class)
public class LocalDateTimeTextTypeHandler extends BaseTypeHandler<LocalDateTime> {

    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, LocalDateTime parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, parameter.format(FMT));
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public LocalDateTime getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    static LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String s = value.replace('T', ' ');
        if (s.length() == 10) {
            s = s + " 00:00:00"; // 兼容旧格式（按天）：视为当天 0 点
        }
        int dot = s.indexOf('.');
        if (dot > 0) {
            s = s.substring(0, dot);
        }
        return LocalDateTime.parse(s, FMT);
    }
}
