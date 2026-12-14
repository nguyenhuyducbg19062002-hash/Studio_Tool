package ark.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Database tạo từ bản cũ có SCRIPT_CLIP.CODE varchar(20): mã ghép nhiều cảnh (vd "EP17-S3-C+EP17-S4-A+EP17-S5-A") phải ghi được. */
class SchemaFixesTest {

    @Test
    void widensOldClipCodeColumn() {
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:schemafix;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("create table SCRIPT_CLIP (ID bigint primary key, CODE varchar(20) not null)");

        new SchemaFixes(jdbc).dropStaleEnumChecks();

        assertEquals(200, jdbc.queryForObject("select CHARACTER_MAXIMUM_LENGTH from INFORMATION_SCHEMA.COLUMNS "
                + "where TABLE_NAME = 'SCRIPT_CLIP' and COLUMN_NAME = 'CODE'", Integer.class));
        jdbc.update("insert into SCRIPT_CLIP (ID, CODE) values (1, ?)", "EP17-S3-C+EP17-S4-A+EP17-S5-A");
        assertEquals(1, jdbc.queryForObject("select count(*) from SCRIPT_CLIP", Integer.class));
    }
}
