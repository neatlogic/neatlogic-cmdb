package neatlogic.module.cmdb.api.resourcecenter.config;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import neatlogic.framework.asynchronization.threadlocal.TenantContext;
import neatlogic.framework.auth.core.AuthAction;
import neatlogic.framework.cmdb.auth.label.CMDB;
import neatlogic.framework.cmdb.dto.resourcecenter.config.ResourceEntityConfigVo;
import neatlogic.framework.cmdb.utils.ResourceEntityFactory;
import neatlogic.framework.common.constvalue.ApiParamType;
import neatlogic.framework.common.dto.BasePageVo;
import neatlogic.framework.dao.mapper.SchemaMapper;
import neatlogic.framework.restful.annotation.*;
import neatlogic.framework.restful.constvalue.OperationTypeEnum;
import neatlogic.framework.restful.core.privateapi.PrivateApiComponentBase;
import neatlogic.framework.util.TableResultUtil;
import neatlogic.module.cmdb.dao.mapper.resourcecenter.ResourceEntityMapper;
import neatlogic.module.cmdb.service.resourcecenter.resource.AssetDetailScene;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.SelectExpressionItem;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@AuthAction(action = CMDB.class)
@OperationType(type = OperationTypeEnum.SEARCH)
public class GetResourceEntityViewDataListApi extends PrivateApiComponentBase {

    @Resource
    private ResourceEntityMapper resourceEntityMapper;

    @Resource
    private SchemaMapper schemaMapper;

    @Override
    public String getName() {
        return "nmcarc.getresourceentityviewdatalistapi.getname";
    }

    /** 使用动态查询预览资产清单，其余场景继续读取数据库视图。 */
    @Input({
            @Param(name = "name", type = ApiParamType.STRING, isRequired = true, desc = "common.name"),
            @Param(name = "currentPage", type = ApiParamType.INTEGER, desc = "common.currentpage"),
            @Param(name = "pageSize", type = ApiParamType.INTEGER, desc = "common.pagesize"),
    })
    @Output({
            @Param(name = "Return", type = ApiParamType.JSONOBJECT, desc = "common.tbodylist")
    })
    @Description(desc = "nmcarc.getresourceentityviewdatalistapi.getname")
    @Override
    public Object myDoService(JSONObject paramObj) throws Exception {
        String name = paramObj.getString("name");
        List<String> fieldNameList = ResourceEntityFactory.getFieldNameListByViewName(name);
        if (CollectionUtils.isEmpty(fieldNameList)) {
            String config = resourceEntityMapper.getResourceEntityConfigByName(name);
            if (StringUtils.isNotBlank(config)) {
                ResourceEntityConfigVo resourceEntityConfigVo = JSONObject.parseObject(config, ResourceEntityConfigVo.class);
                if (resourceEntityConfigVo != null) {
                    String sceneTemplateName = resourceEntityConfigVo.getSceneTemplateName();
                    if (StringUtils.isNotBlank(sceneTemplateName)) {
                        fieldNameList = ResourceEntityFactory.getFieldNameListByViewName(sceneTemplateName);
                    }
                }
            }
        }
        JSONArray theadList = new JSONArray();
        String sceneSql = null;
        List<String> columnNameList;
        if (AssetDetailScene.matches(name)) {
            PlainSelect select = AssetDetailScene.buildSelect();
            sceneSql = select.toString();
            columnNameList = select.getSelectItems().stream()
                    .filter(SelectExpressionItem.class::isInstance)
                    .map(SelectExpressionItem.class::cast)
                    .map(SelectExpressionItem::getAlias)
                    .filter(Objects::nonNull)
                    .map(Alias::getName)
                    .toList();
        } else {
            columnNameList = schemaMapper.getTableOrViewAllColumnNameList(TenantContext.get().getDataDbName(), name);
        }
        for (String fieldName : fieldNameList) {
            if (columnNameList.contains(fieldName)) {
                JSONObject thead = new JSONObject();
                thead.put("key", fieldName);
                thead.put("title", fieldName);
                theadList.add(thead);
            }
        }
        BasePageVo basePageVo = paramObj.toJavaObject(BasePageVo.class);
        int rowNum;
        if (sceneSql != null) {
            rowNum = resourceEntityMapper.countResourceSceneData(sceneSql);
        } else {
            rowNum = resourceEntityMapper.getResourceEntityViewDataCount(name);
        }
        if (rowNum == 0) {
            return new JSONObject();
        }
        basePageVo.setRowNum(rowNum);
        List<Map<String, Object>> tbodyList;
        if (sceneSql != null) {
            tbodyList = resourceEntityMapper.getResourceSceneDataList(sceneSql, basePageVo.getStartNum(), basePageVo.getPageSize());
        } else {
            tbodyList = resourceEntityMapper.getResourceEntityViewDataList(name, basePageVo.getStartNum(), basePageVo.getPageSize());
        }
        return TableResultUtil.getResult(theadList, tbodyList, basePageVo);
    }

    @Override
    public String getToken() {
        return "resourcecenter/resourceentity/viewdata/list";
    }
}
