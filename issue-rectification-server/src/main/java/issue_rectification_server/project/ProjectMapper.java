package issue_rectification_server.project;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.project.entity.Project;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProjectMapper extends BaseMapper<Project> {
    @Select("SELECT * FROM project WHERE id = #{projectId} AND deleted = 0 FOR UPDATE")
    Project lockById(Long projectId);
}
