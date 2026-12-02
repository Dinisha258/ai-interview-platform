-- ----------------------------
-- AIP 业务表(岗位/题库/会话/对话/知识库文档)
-- 报告表见 aip_interview_report.sql
-- 重建命令示例: mysql -uroot -p aip < aip_tables.sql
-- ----------------------------

-- 岗位表
DROP TABLE IF EXISTS aip_position;
CREATE TABLE aip_position (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '岗位主键ID',
  name        varchar(100) NOT NULL                COMMENT '岗位名称',
  status      int          DEFAULT 0               COMMENT '状态(0启用 1停用)',
  create_by   varchar(64)  DEFAULT ''              COMMENT '创建者',
  create_time datetime                            COMMENT '创建时间',
  update_by   varchar(64)  DEFAULT ''              COMMENT '更新者',
  update_time datetime                            COMMENT '更新时间',
  remark      varchar(500) DEFAULT NULL            COMMENT '备注',
  PRIMARY KEY (id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '面试岗位表';

-- 题库表
DROP TABLE IF EXISTS aip_question;
CREATE TABLE aip_question (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '题目主键ID',
  position_id bigint       NOT NULL                COMMENT '关联的岗位ID',
  type        varchar(50)  DEFAULT NULL            COMMENT '题目分类',
  content     text                                  COMMENT '题目内容',
  answer      text                                  COMMENT '标准参考答案及踩分点',
  difficulty  bigint       DEFAULT NULL            COMMENT '难度系数(1-4)',
  create_by   varchar(64)  DEFAULT ''              COMMENT '创建者',
  create_time datetime                            COMMENT '创建时间',
  update_by   varchar(64)  DEFAULT ''              COMMENT '更新者',
  update_time datetime                            COMMENT '更新时间',
  remark      varchar(500) DEFAULT NULL            COMMENT '备注',
  PRIMARY KEY (id),
  KEY idx_position_id (position_id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '题库表';

-- 面试会话流水表
DROP TABLE IF EXISTS aip_interview_session;
CREATE TABLE aip_interview_session (
  id           bigint        NOT NULL AUTO_INCREMENT COMMENT '场次主键ID',
  user_id      bigint        NOT NULL                COMMENT '面试学生ID',
  position_id  bigint        NOT NULL                COMMENT '面试的目标岗位ID',
  target_level int           DEFAULT NULL            COMMENT '目标级别(1实习 2初级 3中级 4高级)',
  status       int           DEFAULT 0               COMMENT '状态(0进行中 1已完成 2已异常中断)',
  total_score  decimal(6,2)  DEFAULT NULL            COMMENT '最终综合得分',
  start_time   datetime                             COMMENT '面试开始时间',
  end_time     datetime                             COMMENT '面试结束时间',
  create_by    varchar(64)   DEFAULT ''              COMMENT '创建者',
  create_time  datetime                             COMMENT '创建时间',
  update_by    varchar(64)   DEFAULT ''              COMMENT '更新者',
  update_time  datetime                             COMMENT '更新时间',
  remark       varchar(500)  DEFAULT NULL            COMMENT '备注',
  PRIMARY KEY (id),
  KEY idx_user_id (user_id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '面试会话流水表';

-- 问答对话明细表
DROP TABLE IF EXISTS aip_interview_dialogue;
CREATE TABLE aip_interview_dialogue (
  id           bigint        NOT NULL AUTO_INCREMENT COMMENT '对话主键ID',
  session_id   bigint        NOT NULL                COMMENT '归属的面试场次ID',
  round_num    int           DEFAULT NULL            COMMENT '轮次序号',
  is_follow_up int           DEFAULT 0               COMMENT '是否为AI发起的追问(0否 1是)',
  ai_content   text                                  COMMENT 'AI抛出的问题',
  user_content text                                  COMMENT '学生回答的文本',
  audio_url    varchar(500)  DEFAULT NULL            COMMENT '学生答题录音文件路径',
  turn_score   decimal(6,2)  DEFAULT NULL            COMMENT '单点打分',
  create_time  datetime                             COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_session_id (session_id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '问答对话明细表';

-- 岗位知识库文档表
DROP TABLE IF EXISTS aip_knowledge_doc;
CREATE TABLE aip_knowledge_doc (
  id               bigint       NOT NULL AUTO_INCREMENT COMMENT '文档主键ID',
  position_id      bigint       NOT NULL                COMMENT '所属岗位ID',
  doc_title        varchar(200) DEFAULT NULL            COMMENT '文档标题',
  file_name        varchar(255) DEFAULT NULL            COMMENT 'MinIO中的实际文件名',
  file_url         varchar(500) DEFAULT NULL            COMMENT '文件访问URL',
  file_size        bigint       DEFAULT NULL            COMMENT '文件大小(字节)',
  file_type        varchar(50)  DEFAULT NULL            COMMENT '文件类型',
  vector_status    int          DEFAULT 0               COMMENT '向量化状态(0未处理 1已向量化 2失败)',
  last_vector_time datetime                            COMMENT '最近一次Embedding时间',
  create_by        varchar(64)  DEFAULT ''              COMMENT '创建者',
  create_time      datetime                            COMMENT '创建时间',
  update_by        varchar(64)  DEFAULT ''              COMMENT '更新者',
  update_time      datetime                            COMMENT '更新时间',
  remark           varchar(500) DEFAULT NULL            COMMENT '备注',
  PRIMARY KEY (id),
  KEY idx_position_id (position_id)
) ENGINE = InnoDB AUTO_INCREMENT = 1 DEFAULT CHARSET = utf8mb4 COMMENT = '岗位知识库文档表';

-- ----------------------------
-- 知识库文档向量分块表(RAG检索用,由Agent服务读写)
-- 向量为 text-embedding-v2 输出的 JSON(1536维)
-- ----------------------------
CREATE TABLE IF NOT EXISTS aip_doc_chunk (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '分块ID',
  doc_id       bigint       NOT NULL                COMMENT '所属文档ID',
  position_id  bigint       DEFAULT NULL            COMMENT '所属岗位ID',
  chunk_index  int          DEFAULT 0               COMMENT '块序号',
  content      text                                  COMMENT '文本分块',
  embedding    mediumtext    DEFAULT NULL            COMMENT '向量(JSON,1536维)',
  create_time  datetime     DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_doc (doc_id),
  KEY idx_pos (position_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '知识库文档向量分块表(RAG检索用)';
