/*
 *
 * Copyright (C) 2025  TechSure Co., Ltd.  All Rights Reserved.
 * This file is part of the NeatLogic software.
 * Licensed under the NeatLogic Sustainable Use License (NSUL), Version 4.x – 2025.
 * You may use this file only in compliance with the License.
 * See the LICENSE file distributed with this work for the full license text.
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *
 */

package neatlogic.module.cmdb.api.group;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import neatlogic.framework.auth.core.AuthAction;
import neatlogic.framework.cmdb.auth.label.CI_MODIFY;
import neatlogic.framework.cmdb.auth.label.GROUP_MODIFY;
import neatlogic.framework.cmdb.dto.group.GroupVo;
import neatlogic.framework.common.constvalue.ApiParamType;
import neatlogic.framework.restful.annotation.*;
import neatlogic.framework.restful.constvalue.OperationTypeEnum;
import neatlogic.framework.restful.core.privateapi.PrivateApiComponentBase;
import neatlogic.framework.util.TableResultUtil;
import neatlogic.module.cmdb.dao.mapper.group.GroupMapper;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

/** 查询团体，团体管理页可按租户配置限制显示的类型。 */
@Service
@AuthAction(action = CI_MODIFY.class)
@AuthAction(action = GROUP_MODIFY.class)
@OperationType(type = OperationTypeEnum.SEARCH)
public class SearchGroupApi extends PrivateApiComponentBase {

    @Resource
    private GroupMapper groupMapper;


    @Override
    public String getToken() {
        return "/cmdb/group/search";
    }

    @Override
    public String getName() {
        return "nmcag.searchgroupapi.getname";
    }

    @Override
    public String getConfig() {
        return null;
    }


    /** 按 ID 轮询时直接返回数组，管理页分页查询同时返回新增弹窗所需的开关。 */
    @Input({@Param(name = "keyword", type = ApiParamType.STRING, desc = "common.keyword"),
            @Param(name = "isActive", type = ApiParamType.INTEGER, desc = "common.isactive", help = "nmcag.searchgroupapi.isactivehelp"),
            @Param(name = "currentPage", type = ApiParamType.INTEGER, desc = "common.currentpage"),
            @Param(name = "pageSize", type = ApiParamType.INTEGER, desc = "common.pagesize"),
            @Param(name = "idList", type = ApiParamType.JSONARRAY, desc = "nmcag.searchgroupapi.idlist", help = "nmcag.searchgroupapi.idlisthelp"),
            @Param(name = "forGroupManage", type = ApiParamType.BOOLEAN, desc = "nmcag.searchgroupapi.forgroupmanage", help = "nmcag.searchgroupapi.forgroupmanagehelp")
    })
    @Output({@Param(explode = GroupVo[].class)})
    @Description(desc = "nmcag.searchgroupapi.description")
    @Override
    public Object myDoService(JSONObject jsonObj) throws Exception {
        GroupVo groupVo = JSON.toJavaObject(jsonObj, GroupVo.class);
        // 仅限制管理页展示，不改变其他调用方的查询范围或团体授权。
        boolean forGroupManage = jsonObj.getBooleanValue("forGroupManage");
        String resourcecenterAuth = forGroupManage ? groupVo.getIsResourcecenterAuth() : null;
        boolean hideAutoexec = forGroupManage && !"1".equals(resourcecenterAuth);
        List<GroupVo> groupList = groupMapper.searchGroup(groupVo, hideAutoexec);
        if (CollectionUtils.isNotEmpty(groupVo.getIdList())) {
            return groupList;
        }
        if (forGroupManage || CollectionUtils.isNotEmpty(groupList)) {
            groupVo.setRowNum(groupMapper.searchGroupCount(groupVo, hideAutoexec));
        }
        JSONObject result = TableResultUtil.getResult(groupList, groupVo);
        if (forGroupManage) {
            result.put("isResourcecenterAuth", resourcecenterAuth);
        }
        return result;
    }
}
