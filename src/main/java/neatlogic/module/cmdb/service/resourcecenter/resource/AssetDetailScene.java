package neatlogic.module.cmdb.service.resourcecenter.resource;

import neatlogic.framework.cmdb.crossover.IResourceBuildSqlCrossoverService;
import neatlogic.framework.cmdb.crossover.IResourceEntityCrossoverService;
import neatlogic.framework.cmdb.dto.resourcecenter.config.ResourceEntityVo;
import neatlogic.framework.cmdb.exception.resourcecenter.ResourceViewFieldMappingException;
import neatlogic.framework.crossover.CrossoverServiceFactory;
import net.sf.jsqlparser.statement.select.PlainSelect;

import java.util.HashMap;

/** 资产清单保留租户场景配置，由 CMDB 在查询时生成 SQL。 */
public final class AssetDetailScene {
    public static final String NAME = "scence_ipobject_detail";

    private AssetDetailScene() {
    }

    /** 判断该场景是否使用动态查询。 */
    public static boolean matches(String sceneName) {
        return NAME.equals(sceneName);
    }

    /** 根据当前租户配置生成与原视图同源的查询。 */
    public static PlainSelect buildSelect() {
        IResourceEntityCrossoverService entityService = CrossoverServiceFactory.getApi(IResourceEntityCrossoverService.class);
        ResourceEntityVo scene = entityService.getResourceEntityByName(NAME);
        if (scene == null) {
            throw new ResourceViewFieldMappingException(NAME);
        }
        IResourceBuildSqlCrossoverService sqlService = CrossoverServiceFactory.getApi(IResourceBuildSqlCrossoverService.class);
        return sqlService.getPlainSelect(sqlService.getResourceEntityConfigVo(scene), new HashMap<>());
    }

    /** 供 MyBatis 作为派生表使用，SQL 来自 CMDB 场景配置。 */
    public static String buildSelectSql() {
        return buildSelect().toString();
    }
}
