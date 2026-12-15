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

package neatlogic.module.cmdb.dao.mapper.group;

import neatlogic.framework.cmdb.dto.group.CiEntityGroupVo;
import neatlogic.framework.cmdb.dto.group.CiGroupVo;
import neatlogic.framework.cmdb.dto.group.GroupAuthVo;
import neatlogic.framework.cmdb.dto.group.GroupVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 维护团体配置、关联配置项和授权范围。 */
public interface GroupMapper {
    int checkGroupNameIsExists(GroupVo groupVo);

    List<GroupVo> getDoingGroupByServerId(GroupVo groupVo);

    int getCiEntityCountByGroupId(Long groupId);

    /** 按展示条件查询团体，按 ID 查询时不分页。 */
    List<GroupVo> searchGroup(@Param("filter") GroupVo groupVo, @Param("hideAutoexec") boolean hideAutoexec);

    /** 使用与列表相同的展示条件统计团体总数。 */
    int searchGroupCount(@Param("filter") GroupVo groupVo, @Param("hideAutoexec") boolean hideAutoexec);

    GroupVo getGroupById(Long id);

    List<CiGroupVo> getCiGroupByCiId(Long ciId);

    List<GroupVo> getGroupByUserUuid(@Param("userUuid") String userUuid,
                                     @Param("teamUuidList") List<String> teamUuidList, @Param("roleUuidList") List<String> roleUuidList);

    List<Long> getGroupIdByUserUuid(@Param("userUuid") String userUuid,
                                    @Param("teamUuidList") List<String> teamUuidList, @Param("roleUuidList") List<String> roleUuidList);

    List<GroupVo> getActiveGroupByCiId(Long ciId);

    /** 查询配置项已关联的团体，同一团体只返回一次。 */
    List<GroupVo> getGroupListByCiEntityId(@Param("ciEntityId") Long ciEntityId);

    List<Long> getCiIdByGroupIdList(@Param("groupIdList") List<Long> groupIdList, @Param("ciIdList") List<Long> ciIdList, @Param("typeList") List<String> typeList);

    List<Long> getCiEntityIdByGroupIdList(@Param("groupIdList") List<Long> groupIdList,
                                          @Param("ciEntityIdList") List<Long> ciEntityIdList, @Param("typeList") List<String> typeList);

    void insertCiEntityGroup(CiEntityGroupVo ciEntityGroupVo);

    void updateGroupCiEntityCount(GroupVo groupVo);

    void updateGroupStatus(GroupVo groupVo);

    void updateGroup(GroupVo groupVo);

    void insertGroup(GroupVo groupVo);

    void insertCiGroup(CiGroupVo ciGroupVo);

    void insertGroupAuth(GroupAuthVo groupAuthVo);

    void deleteGroupById(Long groupId);

    void deleteGroupAuthByGroupId(Long groupId);

    void deleteCiGroupByGroupId(Long groupId);

    void deleteCiEntityGroupByCiEntityIdAndCiGroupId(@Param("ciEntityId") Long ciEntityId, @Param("ciGroupId") Long ciGroupId);

    void deleteCiEntityGroupByGroupId(Long groupId);
}
