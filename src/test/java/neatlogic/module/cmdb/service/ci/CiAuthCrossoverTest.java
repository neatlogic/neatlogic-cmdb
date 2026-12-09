package neatlogic.module.cmdb.service.ci;

import neatlogic.framework.asynchronization.threadlocal.UserContext;
import neatlogic.framework.cmdb.dto.ci.CiAuthVo;
import neatlogic.framework.cmdb.dto.cientity.CiEntityVo;
import neatlogic.framework.cmdb.enums.CiAuthType;
import neatlogic.framework.cmdb.enums.group.GroupType;
import neatlogic.framework.common.constvalue.UserType;
import neatlogic.framework.dto.AuthenticationInfoVo;
import neatlogic.framework.dto.UserVo;
import neatlogic.module.cmdb.dao.mapper.ci.CiAuthMapper;
import neatlogic.module.cmdb.dao.mapper.cientity.CiEntityMapper;
import neatlogic.module.cmdb.dao.mapper.group.GroupMapper;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;

/** 验证模型只扩大查看范围，操作必须命中指定类型团体。 */
public class CiAuthCrossoverTest {
    @Test
    public void combinesReadGrantsWithoutUsingModelGrantForExecution() throws Exception {
        Field instance = CiAuthChecker.class.getDeclaredField("instance");
        instance.setAccessible(true);
        Object previousChecker = instance.get(null);
        UserContext previousUser = UserContext.get();
        UserVo user = new UserVo();
        user.setUuid("");
        UserContext context = UserContext.init(user, new AuthenticationInfoVo(""), "Asia/Hong_Kong");
        try {
            AtomicBoolean modelReadable = new AtomicBoolean(true);
            CiAuthChecker checker = new CiAuthChecker();
            setDependency(checker, "ciAuthMapper", CiAuthMapper.class, (method, args) -> {
                CiAuthVo auth = new CiAuthVo();
                auth.setAction(CiAuthType.CIENTITYQUERY.getValue());
                auth.setAuthType("common");
                auth.setAuthUuid(UserType.ALL.getValue());
                if (modelReadable.get()) {
                    return List.of(auth);
                }
                return List.of();
            });
            setDependency(checker, "groupMapper", GroupMapper.class, (method, args) -> {
                if ("getGroupIdByUserUuid".equals(method)) {
                    return List.of(1L);
                }
                Collection<?> ids = (Collection<?>) args[1];
                Collection<?> types = (Collection<?>) args[2];
                List<Long> matches = new ArrayList<>();
                if (types.contains(GroupType.READONLY.getValue()) && ids.contains(11L)) {
                    matches.add(11L);
                }
                if (types.contains(GroupType.AUTOEXEC.getValue()) && ids.contains(12L)) {
                    matches.add(12L);
                }
                return matches;
            });
            CiEntityAuthorizationCrossoverService service = new CiEntityAuthorizationCrossoverService();
            setDependency(service, "ciEntityMapper", CiEntityMapper.class, (method, args) ->
                    List.of(application(11L), application(12L), application(13L)));
            List<Long> candidates = List.of(11L, 12L, 13L);
            assertEquals(Set.of(11L, 12L, 13L), service.getReadableIds(candidates));
            assertEquals(Set.of(12L), service.getGroupAuthorizedIds(candidates, GroupType.AUTOEXEC));
            modelReadable.set(false);
            assertEquals(Set.of(11L, 12L), service.getReadableIds(candidates));
        } finally {
            instance.set(null, previousChecker);
            context.release();
            if (previousUser != null) {
                UserContext.init(previousUser);
            }
        }
    }

    /** 创建同一应用系统模型中的配置项。 */
    private CiEntityVo application(Long id) {
        CiEntityVo app = new CiEntityVo();
        app.setId(id);
        app.setCiId(10L);
        return app;
    }

    /** 仅在测试中装配 Mapper 替身。 */
    private void setDependency(Object target, String fieldName, Class<?> type, MapperCall call) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }

    private interface MapperCall {
        Object invoke(String method, Object[] arguments);
    }
}
