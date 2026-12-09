package neatlogic.module.cmdb.service.ci;

import neatlogic.framework.cmdb.crossover.ICiEntityAuthorizationCrossoverService;
import neatlogic.framework.cmdb.dto.cientity.CiEntityVo;
import neatlogic.framework.cmdb.enums.group.GroupType;
import neatlogic.module.cmdb.dao.mapper.cientity.CiEntityMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.*;

/** 为跨模块查询提供与配置项详情相同的查看规则和独立的团体能力。 */
@Service
public class CiEntityAuthorizationCrossoverService implements ICiEntityAuthorizationCrossoverService {
    private static final int BATCH_SIZE = 500;

    @Resource
    private CiEntityMapper ciEntityMapper;

    @Override
    public Set<Long> getReadableIds(Collection<Long> ids) {
        Set<Long> result = new HashSet<>();
        Map<Long, Boolean> modelAccess = new HashMap<>();
        List<Long> distinctIds = new ArrayList<>(new LinkedHashSet<>(ids));
        for (int offset = 0; offset < distinctIds.size(); offset += BATCH_SIZE) {
            List<Long> groupCandidates = new ArrayList<>();
            for (CiEntityVo row : ciEntityMapper.getCiEntityBaseInfoByIdList(
                    distinctIds.subList(offset, Math.min(offset + BATCH_SIZE, distinctIds.size())))) {
                if (modelAccess.computeIfAbsent(row.getCiId(),
                        id -> CiAuthChecker.chain().checkCiEntityQueryPrivilege(id).check())) {
                    result.add(row.getId());
                } else {
                    groupCandidates.add(row.getId());
                }
            }
            result.addAll(CiAuthChecker.isCiEntityInGroup(groupCandidates,
                    GroupType.READONLY, GroupType.MAINTAIN, GroupType.AUTOEXEC));
        }
        return result;
    }

    @Override
    public Set<Long> getGroupAuthorizedIds(Collection<Long> ids, GroupType type) {
        Set<Long> result = new HashSet<>();
        List<Long> distinctIds = new ArrayList<>(new LinkedHashSet<>(ids));
        for (int offset = 0; offset < distinctIds.size(); offset += BATCH_SIZE) {
            result.addAll(CiAuthChecker.isCiEntityInGroup(
                    distinctIds.subList(offset, Math.min(offset + BATCH_SIZE, distinctIds.size())), type));
        }
        return result;
    }
}
