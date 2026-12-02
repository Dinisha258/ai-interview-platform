-- ----------------------------
-- 综合评估报告表(面试结束后由AI自动生成)
-- 如果本地数据库已存在此表,无需重复执行
-- ----------------------------
DROP TABLE IF EXISTS aip_interview_report;
CREATE TABLE aip_interview_report (
  id               bigint       NOT NULL AUTO_INCREMENT COMMENT '报告主键ID',
  session_id       bigint       NOT NULL                 COMMENT '关联的面试场次ID',
  radar_dimensions varchar(2000) DEFAULT NULL            COMMENT '雷达图数据(JSON): {"专业知识":85, "逻辑表达":80, ...}',
  highlights       text         DEFAULT NULL              COMMENT 'AI总结的面试亮点',
  weaknesses       text         DEFAULT NULL              COMMENT 'AI总结的核心薄弱点',
  learning_advice  text         DEFAULT NULL              COMMENT '针对性学习和练习建议',
  create_time      datetime     DEFAULT NULL              COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_session_id (session_id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '综合评估报告表';
