package neatlogic.module.cmdb.service.resourcecenter.resource;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import neatlogic.framework.asynchronization.threadlocal.TenantContext;
import neatlogic.framework.cmdb.crossover.IResourceBuildSqlCrossoverService;
import neatlogic.framework.cmdb.crossover.IResourceEntityCrossoverService;
import neatlogic.framework.cmdb.dto.ci.CiVo;
import neatlogic.framework.cmdb.dto.resourcecenter.ResourceVo;
import neatlogic.framework.cmdb.dto.resourcecenter.config.ResourceEntityVo;
import neatlogic.framework.cmdb.dto.resourcecenter.config.SceneEntityVo;
import neatlogic.framework.cmdb.utils.ResourceEntityFactory;
import neatlogic.framework.common.config.Config;
import neatlogic.framework.crossover.CrossoverServiceFactory;
import neatlogic.framework.dao.plugin.CompressHandler;
import neatlogic.framework.dao.plugin.DataSchemaInterceptor;
import neatlogic.module.cmdb.api.resourcecenter.config.GetResourceEntityViewDataListApi;
import neatlogic.module.cmdb.api.resourcecenter.config.SaveResourceEntityApi;
import neatlogic.module.cmdb.dao.mapper.ci.AttrMapper;
import neatlogic.module.cmdb.dao.mapper.ci.CiMapper;
import neatlogic.module.cmdb.dao.mapper.resourcecenter.ResourceEntityMapper;
import neatlogic.module.cmdb.dao.mapper.resourcecenter.ResourceMapper;
import neatlogic.module.cmdb.rebuilddatabaseview.handler.ResourceViewRebuildHandler;
import neatlogic.module.cmdb.service.resourcecenter.ResourceEntityServiceImpl;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.Assert.*;

/** 用隔离数据库验证删除物理视图后，动态查询和原 MyBatis 入口都能读取租户归属。 */
public class AssetDetailSceneTest {
    private TenantContext previousTenant;
    private SqlSession session;
    private JdbcTemplate jdbc;
    private Configuration configuration;
    private ResourceMapper resourceMapper;
    private ResourceEntityMapper sceneMapper;
    private ResourceBuildSqlServiceImpl sqlService;
    private ResourceCenterResourceServiceImpl resourceService;
    private Map<Class<?>, Object> crossoverServices;
    private Map<Class<?>, Object> previousServices;
    private String dataSchema;

    /** 构建带自定义模型关系的租户，使用实际 SQL 生成器和 MyBatis 查询。 */
    @Before
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        previousTenant = TenantContext.get();
        TenantContext.init("asset_detail_test");
        dataSchema = TenantContext.get().getDataDbName();
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
        configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), dataSource));
        configuration.getTypeAliasRegistry().registerAlias("CompressHandler", CompressHandler.class);
        configuration.addInterceptor(new DataSchemaInterceptor());
        loadMapper("ResourceMapper");
        loadMapper("ResourceEntityMapper");
        session = new SqlSessionFactoryBuilder().build(configuration).openSession();
        jdbc = new JdbcTemplate(new SingleConnectionDataSource(session.getConnection(), true));
        sceneMapper = session.getMapper(ResourceEntityMapper.class);
        resourceMapper = session.getMapper(ResourceMapper.class);
        createFixture();

        sqlService = new ResourceBuildSqlServiceImpl();
        ReflectionTestUtils.setField(sqlService, "resourceEntityMapper", sceneMapper);
        ReflectionTestUtils.setField(sqlService, "ciMapper", mapperStub(CiMapper.class, "getCiListByNameList",
                List.of(model(1L, "custom_asset"), model(2L, "custom_module"), model(3L, "custom_app"))));
        ReflectionTestUtils.setField(sqlService, "attrMapper", mapperStub(AttrMapper.class, "getAttrByCiId", List.of()));
        resourceService = new ResourceCenterResourceServiceImpl();
        ReflectionTestUtils.setField(resourceService, "resourceBuildSqlService", sqlService);
        ReflectionTestUtils.setField(resourceService, "resourceMapper", resourceMapper);

        ResourceEntityServiceImpl entityService = new ResourceEntityServiceImpl();
        ReflectionTestUtils.setField(entityService, "resourceEntityMapper", sceneMapper);
        crossoverServices = (Map<Class<?>, Object>) ReflectionTestUtils.getField(CrossoverServiceFactory.class, "apiMap");
        previousServices = new HashMap<>(crossoverServices);
        crossoverServices.put(IResourceEntityCrossoverService.class, entityService);
        crossoverServices.put(IResourceBuildSqlCrossoverService.class, sqlService);
    }

    /** 释放隔离会话和租户上下文。 */
    @After
    public void tearDown() {
        if (previousServices != null) {
            crossoverServices.clear();
            crossoverServices.putAll(previousServices);
        }
        if (session != null) {
            session.close();
        }
        TenantContext.get().release();
        TenantContext.init(previousTenant);
    }

    /** 对照旧物理视图，再通过 Informant 使用的双参数重载和旧 Mapper 验证一致性。 */
    @Test
    public void readsOwnershipAfterRemovingPhysicalView() {
        String sceneSql = AssetDetailScene.buildSelectSql();
        String view = dataSchema + "." + AssetDetailScene.NAME;
        jdbc.execute("CREATE VIEW " + view + " AS " + sceneSql);
        List<Map<String, Object>> baseline = jdbc.queryForList(
                "SELECT id,app_system_id,app_module_id FROM " + view + " ORDER BY id");
        jdbc.execute("DROP VIEW " + view);

        List<ResourceVo> targeted = resourceService.getResourceListByIdList(
                List.of(101L, 102L, 103L), List.of("app_system_id", "app_module_id"));
        assertEquals(baseline, ownershipRows(targeted));
        assertEquals(baseline, ownershipRows(resourceMapper.getResourceListByIdList(List.of(101L, 102L, 103L))));
        assertEquals(Long.valueOf(301), targeted.stream().filter(row -> row.getId().equals(101L)).findFirst().orElseThrow().getAppSystemId());
        assertEquals(3, sceneMapper.countResourceSceneData(sceneSql));
        assertEquals(2, sceneMapper.getResourceSceneDataList(sceneSql, 1, 2).size());
    }

    /** 保存场景会生成查询，且其他场景的 Mapper 仍按其视图名称取数。 */
    @Test
    public void validatesSavedSceneWithoutPhysicalView() throws Exception {
        ResourceEntityVo scene = sceneMapper.getResourceEntityByName(AssetDetailScene.NAME);
        SaveResourceEntityApi save = new SaveResourceEntityApi();
        ReflectionTestUtils.setField(save, "resourceEntityMapper", sceneMapper);
        ReflectionTestUtils.setField(save, "resourceBuildSqlService", sqlService);
        ReflectionTestUtils.setField(save, "ciMapper", mapperStub(CiMapper.class, "getCiByName", model(1L, "custom_asset")));
        JSONObject input = new JSONObject().fluentPut("name", scene.getName()).fluentPut("config", scene.getConfigStr());
        Object previousGzip = ReflectionTestUtils.getField(Config.class, "ENABLE_GZIP");
        try {
            ReflectionTestUtils.setField(Config.class, "ENABLE_GZIP", false);
            assertNotNull(save.myDoService(input));
        } finally {
            ReflectionTestUtils.setField(Config.class, "ENABLE_GZIP", previousGzip);
        }
        assertEquals("ready", sceneMapper.getResourceEntityByName(AssetDetailScene.NAME).getStatus());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.views WHERE table_name = ?",
                Integer.class, AssetDetailScene.NAME).intValue());
        GetResourceEntityViewDataListApi preview = new GetResourceEntityViewDataListApi();
        ReflectionTestUtils.setField(preview, "resourceEntityMapper", sceneMapper);
        JSONObject page = (JSONObject) preview.myDoService(new JSONObject().fluentPut("name", scene.getName())
                .fluentPut("currentPage", 1).fluentPut("pageSize", 2));
        assertEquals(2, page.getJSONArray("tbodyList").size());
    }

    /** 启动检查和手工重建既跳过已配置的资产清单，也跳过内置场景声明。 */
    @Test
    @SuppressWarnings("unchecked")
    public void skipsPhysicalViewRebuildForAssetDetail() {
        ResourceViewRebuildHandler rebuild = new ResourceViewRebuildHandler();
        ReflectionTestUtils.setField(rebuild, "resourceEntityMapper", sceneMapper);
        List<SceneEntityVo> previousScenes = (List<SceneEntityVo>) ReflectionTestUtils.getField(ResourceEntityFactory.class, "sceneEntityList");
        try {
            ReflectionTestUtils.setField(ResourceEntityFactory.class, "sceneEntityList",
                    List.of(ResourceEntityFactory.getSceneEntityByViewName(AssetDetailScene.NAME)));
            assertTrue(rebuild.createViewIfNotExists().isEmpty());
            assertTrue(rebuild.createOrReplaceView().isEmpty());
        } finally {
            ReflectionTestUtils.setField(ResourceEntityFactory.class, "sceneEntityList", previousScenes);
        }
    }

    /** 有名称参数的旧查询只替换资产清单场景的数据来源。 */
    @Test
    public void preservesNamedPhysicalScenes() {
        String statement = ResourceMapper.class.getName() + ".getAppSystemIdListById";
        assertTrue(configuration.getMappedStatement(statement).getBoundSql(
                Map.of("viewName", "another_view", "id", 101L)).getSql().contains("`another_view`"));
        String assetSql = configuration.getMappedStatement(statement).getBoundSql(
                Map.of("viewName", AssetDetailScene.NAME, "id", 101L)).getSql();
        assertTrue(assetSql.contains("cmdb_relentity"));
        assertFalse(assetSql.contains(AssetDetailScene.NAME));
    }

    /** 关系查询执行失败会上抛，调用方可以保留已保存的归属。 */
    @Test
    public void propagatesDatabaseFailureToInformant() {
        jdbc.execute("DROP TABLE cmdb_relentity");
        assertThrows(PersistenceException.class, () -> resourceService.getResourceListByIdList(
                List.of(101L), List.of("app_system_id", "app_module_id")));
    }

    /** 准备完整归属、仅模块、无归属三条资产。 */
    private void createFixture() {
        jdbc.execute("CREATE SCHEMA " + dataSchema);
        for (int modelId = 1; modelId <= 3; modelId++) {
            jdbc.execute("CREATE TABLE " + dataSchema + ".cmdb_" + modelId + " (cientity_id BIGINT PRIMARY KEY)");
        }
        jdbc.execute("CREATE TABLE cmdb_ci (id BIGINT PRIMARY KEY, name VARCHAR(50), label VARCHAR(50))");
        jdbc.execute("CREATE TABLE cmdb_cientity (id BIGINT PRIMARY KEY, ci_id BIGINT, name VARCHAR(50))");
        jdbc.execute("CREATE TABLE cmdb_relentity (from_cientity_id BIGINT, to_cientity_id BIGINT)");
        jdbc.execute("CREATE TABLE cmdb_cientity_expiredtime (cientity_id BIGINT, expired_time TIMESTAMP)");
        jdbc.execute("CREATE TABLE cmdb_resourcecenter_entity (name VARCHAR(100) PRIMARY KEY, label VARCHAR(100),"
                + " status VARCHAR(20), error VARCHAR(200), init_time TIMESTAMP, ci_id BIGINT, config VARCHAR, description VARCHAR)");
        jdbc.execute("INSERT INTO cmdb_ci VALUES (1, 'custom_asset', '资产'), (2, 'custom_module', '模块'), (3, 'custom_app', '系统')");
        jdbc.execute("INSERT INTO cmdb_cientity VALUES (101, 1, 'service-a'), (102, 1, 'service-b'), (103, 1, 'service-c'),"
                + " (201, 2, 'module-a'), (202, 2, 'module-b'), (301, 3, 'app-a')");
        jdbc.execute("INSERT INTO " + dataSchema + ".cmdb_1 VALUES (101), (102), (103)");
        jdbc.execute("INSERT INTO " + dataSchema + ".cmdb_2 VALUES (201), (202)");
        jdbc.execute("INSERT INTO " + dataSchema + ".cmdb_3 VALUES (301)");
        jdbc.execute("INSERT INTO cmdb_relentity VALUES (201, 101), (202, 102), (301, 201)");
        jdbc.update("INSERT INTO cmdb_resourcecenter_entity (name, ci_id, config) VALUES (?, 1, ?)",
                AssetDetailScene.NAME, sceneConfig().toJSONString());
    }

    /** 保留场景的列契约，其余业务字段在测试夹具中配置为空。 */
    private JSONObject sceneConfig() {
        JSONArray fields = new JSONArray();
        for (String field : ResourceEntityFactory.getFieldNameListByViewName(AssetDetailScene.NAME)) {
            if ("id".equals(field)) {
                fields.add(mapping(field, "const", "custom_asset", "_id"));
            } else if ("type_id".equals(field)) {
                fields.add(mapping(field, "const", "custom_asset", "_typeId"));
            } else if ("app_module_id".equals(field)) {
                fields.add(mapping(field, "rel", "custom_module", "_id").fluentPut("direction", "from").fluentPut("toCi", "custom_asset"));
            } else if ("app_system_id".equals(field)) {
                fields.add(mapping(field, "rel", "custom_app", "_id").fluentPut("direction", "from").fluentPut("toCi", "custom_module"));
            } else {
                fields.add(new JSONObject().fluentPut("field", field).fluentPut("type", "empty"));
            }
        }
        return new JSONObject().fluentPut("mainCi", "custom_asset").fluentPut("fieldMappingList", fields);
    }

    /** 将关联查询结果投影为与旧视图相同的字段。 */
    private List<Map<String, Object>> ownershipRows(List<ResourceVo> resources) {
        List<Map<String, Object>> rows = new ArrayList<>();
        resources.stream().sorted(Comparator.comparing(ResourceVo::getId)).forEach(resource -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", resource.getId());
            row.put("app_system_id", resource.getAppSystemId());
            row.put("app_module_id", resource.getAppModuleId());
            rows.add(row);
        });
        return rows;
    }

    /** 注册生产 Mapper XML，确保覆盖实际查询入口。 */
    private void loadMapper(String name) throws Exception {
        String resource = "neatlogic/module/cmdb/dao/mapper/resourcecenter/" + name + ".xml";
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream);
            new XMLMapperBuilder(stream, configuration, resource, configuration.getSqlFragments()).parse();
        }
    }

    /** 构造场景配置中的模型字段映射。 */
    private JSONObject mapping(String field, String type, String model, String attr) {
        return new JSONObject().fluentPut("field", field).fluentPut("type", type).fluentPut("fromCi", model).fluentPut("fromAttr", attr);
    }

    /** 提供生成查询所需的模型元数据。 */
    private CiVo model(long id, String name) {
        CiVo model = new CiVo();
        model.setId(id);
        model.setName(name);
        model.setIsVirtual(0);
        return model;
    }

    /** 仅替换与归属无关的模型元数据读取。 */
    private <T> T mapperStub(Class<T> type, String methodName, Object answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if ("toString".equals(method.getName())) {
                return type.getSimpleName();
            }
            assertEquals(methodName, method.getName());
            return answer;
        }));
    }
}
