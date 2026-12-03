<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" label-width="68px">
      <el-form-item label="岗位" prop="positionId">
        <el-select
          v-model="queryParams.positionId"
          placeholder="全部岗位"
          clearable
          style="width: 200px"
          @change="handlePositionChange"
        >
          <el-option v-for="p in positionOptions" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="面试人" prop="userId">
        <el-select
          v-model="queryParams.userId"
          placeholder="全部面试人(可输入搜索)"
          clearable
          filterable
          style="width: 180px"
        >
          <el-option
            v-for="u in userOptions"
            :key="u.userId"
            :label="u.nickName || u.userName || ('ID:' + u.userId)"
            :value="u.userId"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="目标级别" prop="targetLevel">
        <el-select v-model="queryParams.targetLevel" placeholder="请选择目标级别" clearable>
          <el-option label="实习生" :value="1" />
          <el-option label="初级" :value="2" />
          <el-option label="中级" :value="3" />
          <el-option label="高级" :value="4" />
        </el-select>
      </el-form-item>
      <el-form-item label="综合得分" prop="totalScore">
        <el-input
          v-model="queryParams.totalScore"
          placeholder="请输入综合得分"
          clearable
          @keyup.enter.native="handleQuery"
        />
      </el-form-item>
      <el-form-item label="开始时间" prop="startTime">
        <el-date-picker clearable
          v-model="queryParams.startTime"
          type="date"
          value-format="yyyy-MM-dd"
          placeholder="请选择开始时间">
        </el-date-picker>
      </el-form-item>
      <el-form-item label="结束时间" prop="endTime">
        <el-date-picker clearable
          v-model="queryParams.endTime"
          type="date"
          value-format="yyyy-MM-dd"
          placeholder="请选择面试结束时间">
        </el-date-picker>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button
          type="primary"
          plain
          icon="el-icon-plus"
          size="mini"
          @click="handleAdd"
          v-hasPermi="['aip:session:add']"
        >新增</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="success"
          plain
          icon="el-icon-edit"
          size="mini"
          :disabled="single"
          @click="handleUpdate"
          v-hasPermi="['aip:session:edit']"
        >修改</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="danger"
          plain
          icon="el-icon-delete"
          size="mini"
          :disabled="multiple"
          @click="handleDelete"
          v-hasPermi="['aip:session:remove']"
        >删除</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="warning"
          plain
          icon="el-icon-download"
          size="mini"
          @click="handleExport"
          v-hasPermi="['aip:session:export']"
        >导出</el-button>
      </el-col>
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="sessionList" @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="会话ID" align="center" prop="id" width="80" />
      <el-table-column label="候选人ID" align="center" prop="userId" width="90" />
      <el-table-column label="岗位" align="center" prop="positionName" min-width="140">
        <template slot-scope="scope">
          <span>{{ scope.row.positionName || ('岗位#' + scope.row.positionId) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="目标级别" align="center" prop="targetLevel" width="90">
        <template slot-scope="scope">
          <el-tag size="mini" :type="levelTagType(scope.row.targetLevel)">{{ levelName(scope.row.targetLevel) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status" width="90">
        <template slot-scope="scope">
          <el-tag size="mini" :type="statusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="综合得分" align="center" prop="totalScore" width="90">
        <template slot-scope="scope">
          <span v-if="scope.row.totalScore != null" :class="scoreClass(scope.row.totalScore)">
            {{ Number(scope.row.totalScore).toFixed(1) }}
          </span>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="开始时间" align="center" prop="startTime" width="110">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.startTime, '{y}-{m}-{d}') }}</span>
        </template>
      </el-table-column>
      <el-table-column label="结束时间" align="center" prop="endTime" width="110">
        <template slot-scope="scope">
          <span>{{ scope.row.endTime ? parseTime(scope.row.endTime, '{y}-{m}-{d}') : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" class-name="small-padding fixed-width" width="200">
        <template slot-scope="scope">
          <el-button
            size="mini"
            type="text"
            icon="el-icon-chat-dot-round"
            @click="handleViewDialogues(scope.row)"
            v-hasPermi="['aip:session:query', 'aip:dialogue:query']"
          >对话</el-button>
          <el-button
            size="mini"
            type="text"
            icon="el-icon-edit"
            @click="handleUpdate(scope.row)"
            v-hasPermi="['aip:session:edit']"
          >修改</el-button>
          <el-button
            size="mini"
            type="text"
            icon="el-icon-delete"
            @click="handleDelete(scope.row)"
            v-hasPermi="['aip:session:remove']"
          >删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    
    <pagination
      v-show="total>0"
      :total="total"
      :page.sync="queryParams.pageNum"
      :limit.sync="queryParams.pageSize"
      @pagination="getList"
    />

    <!-- 添加或修改面试会话流水对话框 -->
    <el-dialog :title="title" :visible.sync="open" width="500px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="面试学生ID" prop="userId">
          <el-input v-model="form.userId" placeholder="请输入面试学生ID" />
        </el-form-item>
        <el-form-item label="面试的目标岗位ID" prop="positionId">
          <el-input v-model="form.positionId" placeholder="请输入面试的目标岗位ID" />
        </el-form-item>
        <el-form-item label="目标级别" prop="targetLevel">
          <el-input v-model="form.targetLevel" placeholder="请输入目标级别" />
        </el-form-item>
        <el-form-item label="最终综合得分" prop="totalScore">
          <el-input v-model="form.totalScore" placeholder="请输入最终综合得分" />
        </el-form-item>
        <el-form-item label="面试开始时间" prop="startTime">
          <el-date-picker clearable
            v-model="form.startTime"
            type="date"
            value-format="yyyy-MM-dd"
            placeholder="请选择面试开始时间">
          </el-date-picker>
        </el-form-item>
        <el-form-item label="面试结束时间" prop="endTime">
          <el-date-picker clearable
            v-model="form.endTime"
            type="date"
            value-format="yyyy-MM-dd"
            placeholder="请选择面试结束时间">
          </el-date-picker>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" placeholder="请输入内容" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 该会话的对话记录(合并原独立"对话记录"栏目,按会话上下文查看) -->
    <el-dialog
      :title="'对话记录 · 会话 ' + (currentRow ? currentRow.id : '')"
      :visible.sync="dialoguesOpen"
      width="680px"
      append-to-body
      top="6vh"
    >
      <div class="dialogue-view" v-loading="dialoguesLoading">
        <div v-if="!dialoguesLoading && dialogueMsgs.length === 0" class="dialogue-empty">
          暂无对话记录
        </div>
        <div
          v-for="(m, i) in dialogueMsgs"
          :key="i"
          :class="['dv-row', m.role === 'user' ? 'dv-user' : 'dv-ai']"
        >
          <div class="dv-bubble">
            <div class="dv-meta">
              {{ m.role === 'user' ? '候选人' : 'AI 面试官' }}
              <span v-if="m.score != null" class="dv-score">本轮 {{ m.score }} 分</span>
            </div>
            <div class="dv-text">{{ m.content }}</div>
          </div>
        </div>
      </div>
      <div slot="footer" class="dialog-footer">
        <el-button @click="dialoguesOpen = false">关 闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listSession, getSession, delSession, addSession, updateSession, listSessionCandidates } from "@/api/aip/session"
import { listPosition } from "@/api/aip/position"
import { listDialogue } from "@/api/aip/dialogue"

export default {
  name: "Session",
  data() {
    return {
      // 遮罩层
      loading: true,
      // 选中数组
      ids: [],
      // 非单个禁用
      single: true,
      // 非多个禁用
      multiple: true,
      // 显示搜索条件
      showSearch: true,
      // 总条数
      total: 0,
      // 面试会话流水表格数据
      sessionList: [],
      // 岗位下拉选项
      positionOptions: [],
      // 面试人下拉选项(有会话的人,支持输入搜索)
      userOptions: [],
      // 筛选防抖定时器
      filterTimer: null,
      // 弹出层标题
      title: "",
      // 是否显示弹出层
      open: false,
      // 对话记录弹窗
      dialoguesOpen: false,
      dialoguesLoading: false,
      dialogueMsgs: [],
      currentRow: null,
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        userId: null,
        positionId: null,
        targetLevel: null,
        status: null,
        totalScore: null,
        startTime: null,
        endTime: null,
      },
      // 表单参数
      form: {},
      // 表单校验
      rules: {
      }
    }
  },
  computed: {
    /** 搜索条件指纹(不含分页参数):任一筛选变化即触发自动刷新 */
    filterKey() {
      const q = this.queryParams
      return [q.positionId, q.userId, q.targetLevel, q.totalScore, q.startTime, q.endTime].join('|')
    }
  },
  watch: {
    /** 筛选条件变化 → 防抖自动查询(无需点搜索按钮;分页翻页不受影响) */
    filterKey() {
      clearTimeout(this.filterTimer)
      this.filterTimer = setTimeout(() => {
        this.queryParams.pageNum = 1
        this.getList()
      }, 400)
    }
  },
  created() {
    this.loadPositions()
    this.loadUsers()
    this.getList()
  },
  beforeDestroy() {
    clearTimeout(this.filterTimer)
  },
  methods: {
    /** 加载岗位下拉选项 */
    loadPositions() {
      listPosition({ pageNum: 1, pageSize: 999 }).then(res => {
        this.positionOptions = res.rows || []
      }).catch(() => {})
    },
    /** 加载面试人下拉选项(positionId为空=全部有会话的人;支持filterable输入搜索) */
    loadUsers() {
      listSessionCandidates(this.queryParams.positionId || undefined).then(res => {
        this.userOptions = res.data || []
      }).catch(() => {
        this.userOptions = []
      })
    },
    /** 切换岗位:清空已选面试人并重载选项(列表由 watch 防抖自动刷新) */
    handlePositionChange(val) {
      this.queryParams.positionId = val || null
      this.queryParams.userId = null
      this.loadUsers()
    },
    /** 查询面试会话流水列表 */
    getList() {
      this.loading = true
      listSession(this.queryParams).then(response => {
        this.sessionList = response.rows
        this.total = response.total
        this.loading = false
      })
    },
    // 取消按钮
    cancel() {
      this.open = false
      this.reset()
    },
    // 表单重置
    reset() {
      this.form = {
        id: null,
        userId: null,
        positionId: null,
        targetLevel: null,
        status: null,
        totalScore: null,
        startTime: null,
        endTime: null,
        createBy: null,
        createTime: null,
        updateBy: null,
        updateTime: null,
        remark: null
      }
      this.resetForm("form")
    },
    /** 搜索按钮操作 */
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    /** 重置按钮操作:清空两个下拉并恢复全量面试人选项 */
    resetQuery() {
      this.resetForm("queryForm")
      this.queryParams.positionId = null
      this.queryParams.userId = null
      this.loadUsers()
      this.handleQuery()
    },
    // 多选框选中数据
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.id)
      this.single = selection.length!==1
      this.multiple = !selection.length
    },
    /** 新增按钮操作 */
    handleAdd() {
      this.reset()
      this.open = true
      this.title = "添加面试会话流水"
    },
    /** 修改按钮操作 */
    handleUpdate(row) {
      this.reset()
      const id = row.id || this.ids
      getSession(id).then(response => {
        this.form = response.data
        this.open = true
        this.title = "修改面试会话流水"
      })
    },
    /** 提交按钮 */
    submitForm() {
      this.$refs["form"].validate(valid => {
        if (valid) {
          if (this.form.id != null) {
            updateSession(this.form).then(response => {
              this.$modal.msgSuccess("修改成功")
              this.open = false
              this.getList()
            })
          } else {
            addSession(this.form).then(response => {
              this.$modal.msgSuccess("新增成功")
              this.open = false
              this.getList()
            })
          }
        }
      })
    },
    /** 删除按钮操作 */
    handleDelete(row) {
      const ids = row.id || this.ids
      this.$modal.confirm('是否确认删除面试会话流水编号为"' + ids + '"的数据项？').then(function() {
        return delSession(ids)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('aip/session/export', {
        ...this.queryParams
      }, `session_${new Date().getTime()}.xlsx`)
    },
    /** 查看该会话的对话记录(合并原独立"对话记录"栏目) */
    handleViewDialogues(row) {
      this.currentRow = row
      this.dialogueMsgs = []
      this.dialoguesOpen = true
      this.dialoguesLoading = true
      listDialogue({ pageNum: 1, pageSize: 200, sessionId: row.id })
        .then(response => {
          const msgs = []
          ;(response.rows || []).forEach(d => {
            if (d.userContent) msgs.push({ role: 'user', content: d.userContent })
            if (d.aiContent) msgs.push({ role: 'ai', content: d.aiContent, score: d.turnScore })
          })
          this.dialogueMsgs = msgs
          this.dialoguesLoading = false
        })
        .catch(() => {
          this.dialoguesLoading = false
        })
    },
    /** 级别/状态/得分 展示辅助 */
    levelName(level) {
      const map = { 1: '实习生', 2: '初级', 3: '中级', 4: '高级' }
      return map[level] || '未知'
    },
    levelTagType(level) {
      const map = { 1: 'info', 2: '', 3: 'warning', 4: 'danger' }
      return map[level] || 'info'
    },
    statusText(status) {
      const map = { 0: '进行中', 1: '已结束', 2: '异常' }
      return map[status] !== undefined ? map[status] : '未知'
    },
    statusType(status) {
      const map = { 0: 'success', 1: 'info', 2: 'danger' }
      return map[status] || 'info'
    },
    scoreClass(score) {
      const s = Number(score || 0)
      if (s >= 80) return 'score-good'
      if (s >= 60) return 'score-mid'
      return 'score-low'
    }
  }
}
</script>

<style scoped>
/* 对话记录弹窗:聊天气泡式展示 */
.dialogue-view {
  max-height: 55vh;
  overflow-y: auto;
  padding: 4px 8px;
  background: #f7f8fa;
  border-radius: 8px;
}

.dialogue-empty {
  text-align: center;
  color: #909399;
  padding: 40px 0;
  font-size: 13px;
}

.dv-row {
  display: flex;
  margin-bottom: 12px;
}

.dv-user {
  justify-content: flex-end;
}

.dv-ai {
  justify-content: flex-start;
}

.dv-bubble {
  max-width: 78%;
  padding: 8px 12px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #ebeef5;
}

.dv-user .dv-bubble {
  background: #e8f7e0;
  border-color: #d5efc8;
}

.dv-meta {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}

.dv-score {
  color: #e6a23c;
  margin-left: 6px;
}

.dv-text {
  font-size: 13px;
  color: #303133;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

/* 列表得分着色 */
.score-good { color: #67c23a; font-weight: bold; }
.score-mid { color: #e6a23c; font-weight: bold; }
.score-low { color: #f56c6c; font-weight: bold; }
</style>
