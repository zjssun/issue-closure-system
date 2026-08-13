package issue_rectification_server.user;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import issue_rectification_server.project.entity.ProjectMember;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MybatisConfigurationTest {
    @Test
    void insertFillPopulatesProjectMemberJoinedAtAndUpdatedAt() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ProjectMember.class);

        MetaObjectHandler handler = new MybatisConfiguration().auditMetaObjectHandler();
        ProjectMember member = new ProjectMember();
        MetaObject metaObject = SystemMetaObject.forObject(member);

        handler.insertFill(metaObject);

        assertThat(member.getJoinedAt()).isNotNull();
        assertThat(member.getUpdatedAt()).isNotNull();
        assertThat(member.getJoinedAt()).isEqualTo(member.getUpdatedAt());
    }
}