-- ----------------------------
-- AI面试平台菜单数据(若依菜单存于 sys_menu,换库部署时必须导入)
-- 导入命令: mysql -uroot -p aip < aip_menu.sql
-- ----------------------------
DELETE FROM sys_menu WHERE menu_id BETWEEN 1100 AND 1199;

-- 顶层目录
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1100, 'AI面试', 0, 0, 'aip', NULL, '', '', 1, 0, 'M', '0', '0', '', 'guide', 'admin', sysdate(), '', NULL, 'AI面试平台目录(排最前,在系统管理之上)');

-- 页面菜单(2026-11 栏目简化:岗位/题库/知识库并入"面试配置"三合一页,
--           对话记录并入会话页弹窗;旧栏目仅隐藏 visible='1',路由与按钮权限保留,可随时恢复)
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1101, '在线面试',   1100, 1, 'chat',     'aip/InterviewChat/index', '', '', 1, 0, 'C', '0', '0', 'aip:chat:list',     'message',      'admin', sysdate(), '', NULL, '在线面试聊天页'),
(1110, '面试配置',   1100, 2, 'config',   'aip/config/index',        '', '', 1, 0, 'C', '0', '0', 'aip:position:list', 'tool',         'admin', sysdate(), '', NULL, '岗位/题库/知识库 三合一页'),
(1104, '面试会话',   1100, 3, 'session',  'aip/session/index',       '', '', 1, 0, 'C', '0', '0', 'aip:session:list',  'monitor',      'admin', sysdate(), '', NULL, '面试会话流水(含对话记录弹窗)'),
(1106, '面试报告',   1100, 4, 'report',   'aip/report/index',        '', '', 1, 0, 'C', '0', '0', 'aip:report:list',   'chart',        'admin', sysdate(), '', NULL, '综合评估报告'),
(1108, '候选人管理', 1100, 5, 'candidate', 'aip/candidate/index',    '', '', 1, 0, 'C', '0', '0', 'aip:candidate:list', 'peoples',      'admin', sysdate(), '', NULL, '候选人账号管理(企业端)'),
(1109, '我的报告',   1100, 6, 'myreport',  'aip/myreport/index',     '', '', 1, 0, 'C', '0', '0', 'aip:myreport:list',  'chart',        'admin', sysdate(), '', NULL, '候选人查看本人面试报告'),
(1102, '岗位管理',   1100, 92, 'position', 'aip/position/index',     '', '', 1, 0, 'C', '1', '0', 'aip:position:list', 'tree-table',   'admin', sysdate(), '', NULL, '已并入面试配置(保留路由)'),
(1103, '题库管理',   1100, 93, 'question', 'aip/question/index',     '', '', 1, 0, 'C', '1', '0', 'aip:question:list', 'education',    'admin', sysdate(), '', NULL, '已并入面试配置(保留路由)'),
(1105, '对话记录',   1100, 95, 'dialogue', 'aip/dialogue/index',     '', '', 1, 0, 'C', '1', '0', 'aip:dialogue:list', 'documentation', 'admin', sysdate(), '', NULL, '已并入会话页对话弹窗(保留路由)'),
(1107, '知识库文档', 1100, 97, 'doc',      'aip/doc/index',          '', '', 1, 0, 'C', '1', '0', 'aip:doc:list',      'tool',         'admin', sysdate(), '', NULL, '已并入面试配置(保留路由)');

-- 按钮权限
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1120, '岗位查询', 1102, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:position:query',   '#', 'admin', sysdate(), '', NULL, ''),
(1121, '岗位新增', 1102, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:position:add',     '#', 'admin', sysdate(), '', NULL, ''),
(1122, '岗位修改', 1102, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:position:edit',    '#', 'admin', sysdate(), '', NULL, ''),
(1123, '岗位删除', 1102, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:position:remove',  '#', 'admin', sysdate(), '', NULL, ''),
(1124, '岗位导出', 1102, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:position:export',  '#', 'admin', sysdate(), '', NULL, ''),

(1130, '题库查询', 1103, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:question:query',   '#', 'admin', sysdate(), '', NULL, ''),
(1131, '题库新增', 1103, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:question:add',     '#', 'admin', sysdate(), '', NULL, ''),
(1132, '题库修改', 1103, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:question:edit',    '#', 'admin', sysdate(), '', NULL, ''),
(1133, '题库删除', 1103, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:question:remove',  '#', 'admin', sysdate(), '', NULL, ''),
(1134, '题库导出', 1103, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:question:export',  '#', 'admin', sysdate(), '', NULL, ''),

(1140, '会话查询', 1104, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:session:query',    '#', 'admin', sysdate(), '', NULL, ''),
(1141, '会话新增', 1104, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:session:add',      '#', 'admin', sysdate(), '', NULL, ''),
(1142, '会话修改', 1104, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:session:edit',     '#', 'admin', sysdate(), '', NULL, ''),
(1143, '会话删除', 1104, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:session:remove',   '#', 'admin', sysdate(), '', NULL, ''),
(1144, '会话导出', 1104, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:session:export',   '#', 'admin', sysdate(), '', NULL, ''),

(1150, '对话查询', 1105, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:dialogue:query',   '#', 'admin', sysdate(), '', NULL, ''),
(1151, '对话新增', 1105, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:dialogue:add',     '#', 'admin', sysdate(), '', NULL, ''),
(1152, '对话修改', 1105, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:dialogue:edit',    '#', 'admin', sysdate(), '', NULL, ''),
(1153, '对话删除', 1105, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:dialogue:remove',  '#', 'admin', sysdate(), '', NULL, ''),
(1154, '对话导出', 1105, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:dialogue:export',  '#', 'admin', sysdate(), '', NULL, ''),

(1160, '报告查询', 1106, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:report:query',     '#', 'admin', sysdate(), '', NULL, ''),
(1161, '报告删除', 1106, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:report:remove',    '#', 'admin', sysdate(), '', NULL, ''),
(1165, '报告重新生成', 1106, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:report:regenerate','#', 'admin', sysdate(), '', NULL, ''),

(1170, '文档查询', 1107, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:doc:query',        '#', 'admin', sysdate(), '', NULL, ''),
(1171, '文档新增', 1107, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:doc:add',          '#', 'admin', sysdate(), '', NULL, ''),
(1172, '文档修改', 1107, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:doc:edit',         '#', 'admin', sysdate(), '', NULL, ''),
(1173, '文档删除', 1107, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:doc:remove',       '#', 'admin', sysdate(), '', NULL, ''),
(1174, '文档导出', 1107, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:doc:export',       '#', 'admin', sysdate(), '', NULL, '');

-- ----------------------------
-- 企业端/面试端拆分:候选人角色 + 候选人管理/我的报告菜单
-- ----------------------------
-- 候选人角色(role_id=3)
-- 注意:只重建角色与菜单映射,绝不能删 sys_user_role(否则会抹掉所有候选人的角色绑定)
DELETE FROM sys_role_menu WHERE role_id = 3;
DELETE FROM sys_role WHERE role_key = 'candidate';
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, remark) VALUES
(3, '候选人', 'candidate', 3, '1', 1, 1, '0', '0', 'admin', sysdate(), '面试端角色:仅可在线面试与查看本人报告');

-- 候选人管理(企业端) / 我的报告(面试端) —— 已并入上方主 INSERT(见1108/1109),此处不再重复

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1180, '候选人查询', 1108, 1, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:candidate:query',   '#', 'admin', sysdate(), '', NULL, ''),
(1181, '候选人新增', 1108, 2, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:candidate:add',     '#', 'admin', sysdate(), '', NULL, ''),
(1182, '候选人修改', 1108, 3, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:candidate:edit',    '#', 'admin', sysdate(), '', NULL, ''),
(1183, '候选人删除', 1108, 4, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:candidate:remove',  '#', 'admin', sysdate(), '', NULL, ''),
(1184, '密码重置',   1108, 5, '', '', '', '', 1, 0, 'F', '0', '0', 'aip:candidate:resetPwd','#', 'admin', sysdate(), '', NULL, '');

-- 候选人角色可见菜单:AI面试目录 + 在线面试 + 我的报告
INSERT INTO sys_role_menu (role_id, menu_id) VALUES (3, 1100), (3, 1101), (3, 1109);

-- ----------------------------
-- 栏目简化收尾(2026-11)
-- ----------------------------
-- common角色原已拥有被合并栏目,同步授予"面试配置"
DELETE FROM sys_role_menu WHERE menu_id = 1110;
INSERT INTO sys_role_menu (role_id, menu_id) VALUES (2, 1110);

-- 隐藏若依模板自带的"系统工具"栏目(表单构建/代码生成/系统接口,产品不需要);
-- 如需恢复: UPDATE sys_menu SET visible='0' WHERE menu_id = 3;
UPDATE sys_menu SET visible = '1' WHERE menu_id = 3;
