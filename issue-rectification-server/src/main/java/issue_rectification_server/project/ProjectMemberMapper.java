package issue_rectification_server.project;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.project.entity.ProjectMember;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProjectMemberMapper extends BaseMapper<ProjectMember> { }
