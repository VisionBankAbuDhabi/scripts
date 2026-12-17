package io.visionbank.usermigration.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Null-safe column readers for the MSSQL types used by the legacy tables. */
public final class RowReaders {

    private RowReaders() {
    }

    /** uniqueidentifier -> UUID (read as string: portable across driver versions). */
    public static UUID uuid(ResultSet rs, String col) throws SQLException {
        String v = rs.getString(col);
        return v == null ? null : UUID.fromString(v);
    }

    /** datetimeoffset -> OffsetDateTime (keeps the original offset). */
    public static OffsetDateTime offsetDateTime(ResultSet rs, String col) throws SQLException {
        return rs.getObject(col, OffsetDateTime.class);
    }

    /** date -> LocalDate; null stays null. */
    public static java.time.LocalDate localDate(ResultSet rs, String col) throws SQLException {
        java.sql.Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }

    /** nullable int. */
    public static Integer integer(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    /** nullable bit -> Boolean. */
    public static Boolean bool(ResultSet rs, String col) throws SQLException {
        boolean v = rs.getBoolean(col);
        return rs.wasNull() ? null : v;
    }

    /** nullable numeric / bigint -> BigDecimal. */
    public static java.math.BigDecimal decimal(ResultSet rs, String col) throws SQLException {
        return rs.getBigDecimal(col);
    }
}
