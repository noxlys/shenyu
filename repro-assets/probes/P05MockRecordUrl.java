import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.shenyu.admin.mapper.MockRequestRecordMapper;
import org.apache.shenyu.admin.model.entity.MockRequestRecordDO;
import org.apache.shenyu.admin.model.query.MockRequestRecordQuery;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

/**
 * Runs the real mapper XML from shenyu-admin against H2 with one row whose url is set,
 * then compares the SQL column with the value mapped into MockRequestRecordDO.
 */
public final class P05MockRecordUrl {

    private static final String URL = "jdbc:h2:mem:mockrec;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    public static void main(String[] args) throws Exception {
        try (Connection connection = java.sql.DriverManager.getConnection(URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE mock_request_record ("
                    + "id varchar(128) not null primary key, api_id varchar(128) not null, host varchar(64) not null,"
                    + "port int not null, url varchar(1024) not null, path_variable varchar(255) not null,"
                    + "query varchar(1024) not null, header clob not null, body clob,"
                    + "date_created timestamp not null, date_updated timestamp not null)");
            statement.execute("INSERT INTO mock_request_record VALUES ("
                    + "'rec-1','api-1','127.0.0.1',8080,'http://127.0.0.1:8080/api/users/42','42','page=2',"
                    + "'{\"X-Trace\":\"t-1\"}','{\"name\":\"ann\"}', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
            try (ResultSet rs = statement.executeQuery("SELECT url FROM mock_request_record WHERE id='rec-1'")) {
                rs.next();
                System.out.println("SQL  SELECT url            = " + rs.getString(1));
            }
        }

        Configuration configuration = new Configuration();
        configuration.setEnvironment(new Environment("test",
                new JdbcTransactionFactory(), new PooledDataSource("org.h2.Driver", URL, "sa", "")));
        configuration.setDatabaseId("mysql");
        Path mapperXml = Path.of("/tmp/shenyu-repro/res/mock-request-record-sqlmap.xml");
        try (InputStream in = Files.newInputStream(mapperXml)) {
            new XMLMapperBuilder(in, configuration, mapperXml.toString(), configuration.getSqlFragments()).parse();
        }
        SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);

        try (SqlSession session = factory.openSession()) {
            MockRequestRecordMapper mapper = session.getMapper(MockRequestRecordMapper.class);

            MockRequestRecordDO byId = mapper.queryById("rec-1");
            System.out.println("queryById(...).getUrl()    = " + byId.getUrl() + "   <-- expected http://127.0.0.1:8080/api/users/42");

            MockRequestRecordQuery query = new MockRequestRecordQuery();
            query.setApiId("api-1");
            List<MockRequestRecordDO> list = mapper.selectByQuery(query);
            System.out.println("selectByQuery(...).get(0)  = " + list.get(0).getUrl()
                    + "   <-- listByPage / queryByApiId path, same null");
            System.out.println("other mapped fields        = host=" + byId.getHost() + ", port=" + byId.getPort()
                    + ", pathVariable=" + byId.getPathVariable() + ", query=" + byId.getQuery());
            System.out.println("url is null                = " + (byId.getUrl() == null && list.get(0).getUrl() == null));
            System.out.println("resultMap columns          = " + configuration.getResultMap(
                    "org.apache.shenyu.admin.mapper.MockRequestRecordMapper.MockRequestRecordMap").getResultMappings().stream()
                    .map(m -> m.getColumn()).sorted().toList());
        }
    }
}
