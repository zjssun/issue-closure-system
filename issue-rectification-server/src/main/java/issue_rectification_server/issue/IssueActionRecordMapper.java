package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.issue.entity.IssueActionRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface IssueActionRecordMapper extends BaseMapper<IssueActionRecord> {
    @Select("""
        SELECT *
        FROM issue_action_record
        WHERE operator_id = #{operatorId} AND client_action_id = #{clientActionId}
        LIMIT 1
        FOR UPDATE
        """)
    IssueActionRecord selectByClientActionForUpdate(@Param("operatorId") Long operatorId,
                                                     @Param("clientActionId") String clientActionId);
}
