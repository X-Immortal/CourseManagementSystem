package edu.course.progress;

import java.math.BigDecimal;
import java.time.Instant;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("course_result_correction")
public class CourseResultCorrection {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long resultId;
    public BigDecimal prevScore;
    public BigDecimal newScore;
    public Boolean prevPassed;
    public Boolean newPassed;
    public BigDecimal prevRecognizedCredits;
    public BigDecimal newRecognizedCredits;
    public Long prevCategoryId;
    public Long newCategoryId;
    public RecognitionStatus prevRecognitionStatus;
    public RecognitionStatus newRecognitionStatus;
    public String prevRecognitionRule;
    public String newRecognitionRule;
    public String reason;
    public Long correctedBy;
    public Instant correctedAt;
}
