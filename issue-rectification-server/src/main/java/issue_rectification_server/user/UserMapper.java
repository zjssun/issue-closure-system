package issue_rectification_server.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.user.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> { }
