package com.smlj.mondrianblocks.support;

import com.smlj.mondrianblocks.model.BlockPos;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;
import org.postgresql.util.PGobject;

import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * block_pos[] <-> List&lt;BlockPos&gt;
 *
 * 读：ResultSet.getArray() 拿到的元素是 PGobject（type=block_pos），文本形如 (4,1,5,f)，逐个解析。
 * 写：包装成 type=block_pos[] 的 PGobject，按 Types.OTHER 传给驱动，等价于 {"(4,1,5,f)",...}。
 *
 * 只在 Mapper 里显式引用（@Result / #{...,typeHandler=...}），不做全局注册，
 * 避免 @MappedTypes(List.class) 误伤其它 List 参数。
 */
@MappedTypes(List.class)
@MappedJdbcTypes(JdbcType.ARRAY)
public class BlockPosArrayTypeHandler extends BaseTypeHandler<List<BlockPos>> {

    private static final String PG_ARRAY_TYPE = "block_pos[]";

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<BlockPos> parameter, JdbcType jdbcType)
            throws SQLException {
        PGobject pg = new PGobject();
        pg.setType(PG_ARRAY_TYPE);
        pg.setValue(toLiteral(parameter));
        ps.setObject(i, pg, Types.OTHER);
    }

    @Override
    public List<BlockPos> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getArray(columnName));
    }

    @Override
    public List<BlockPos> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getArray(columnIndex));
    }

    @Override
    public List<BlockPos> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getArray(columnIndex));
    }

    private static String toLiteral(List<BlockPos> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder(blocks.size() * 16).append('{');
        for (int i = 0; i < blocks.size(); i++) {
            BlockPos b = blocks.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("\"(")
                    .append(b.id()).append(',')
                    .append(b.r()).append(',')
                    .append(b.c()).append(',')
                    .append(b.rot() ? 't' : 'f')
                    .append(")\"");
        }
        return sb.append('}').toString();
    }

    private static List<BlockPos> parse(Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        Object raw = array.getArray();
        if (!(raw instanceof Object[] items) || items.length == 0) {
            return List.of();
        }
        List<BlockPos> out = new ArrayList<>(items.length);
        for (Object item : items) {
            if (item == null) {
                continue;
            }
            String text = item instanceof PGobject pg ? pg.getValue() : String.valueOf(item);
            BlockPos pos = parseOne(text);
            if (pos != null) {
                out.add(pos);
            }
        }
        return out;
    }

    /**
     * 形如 (4,1,5,f) -> BlockPos(4,1,5,false)
     */
    private static BlockPos parseOne(String text) throws SQLException {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.startsWith("(")) {
            s = s.substring(1);
        }
        if (s.endsWith(")")) {
            s = s.substring(0, s.length() - 1);
        }
        String[] parts = s.split(",", -1);
        if (parts.length < 4) {
            return null;
        }
        try {
            return new BlockPos(
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()),
                    "t".equalsIgnoreCase(parts[3].trim())
            );
        } catch (NumberFormatException e) {
            throw new SQLException("block_pos 解析失败: " + text, e);
        }
    }
}
