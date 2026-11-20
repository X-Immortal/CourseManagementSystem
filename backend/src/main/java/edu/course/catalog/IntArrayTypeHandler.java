package edu.course.catalog;

import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

public class IntArrayTypeHandler extends BaseTypeHandler<List<Integer>> {
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<Integer> parameter, JdbcType jdbcType)
            throws SQLException {
        Integer[] values = parameter.toArray(Integer[]::new);
        Array sqlArray = ps.getConnection().createArrayOf("integer", values);
        ps.setArray(i, sqlArray);
    }

    @Override
    public List<Integer> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toList(rs.getArray(columnName));
    }

    @Override
    public List<Integer> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toList(rs.getArray(columnIndex));
    }

    @Override
    public List<Integer> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toList(cs.getArray(columnIndex));
    }

    private static List<Integer> toList(Array sqlArray) throws SQLException {
        if (sqlArray == null) {
            return List.of();
        }
        try {
            Object raw = sqlArray.getArray();
            if (raw instanceof Integer[] ints) {
                return List.of(ints);
            }
            if (raw instanceof Object[] objects) {
                List<Integer> list = new ArrayList<>(objects.length);
                for (Object item : objects) {
                    if (item instanceof Number n) {
                        list.add(n.intValue());
                    }
                }
                return List.copyOf(list);
            }
            return List.of();
        } finally {
            sqlArray.free();
        }
    }
}
