<template>
  <div class="app-container">
    <!-- 工具栏 -->
    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="el-icon-refresh" size="mini" :loading="listLoading" @click="getList">刷新</el-button>
      </el-col>
    </el-row>

    <!-- 我的报告列表 -->
    <el-table v-loading="listLoading" :data="reportList">
      <el-table-column label="面试岗位" align="center" prop="positionName" />
      <el-table-column label="目标等级" align="center" prop="targetLevel">
        <template slot-scope="scope">
          <el-tag size="mini">{{ levelName(scope.row.targetLevel) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="综合得分" align="center" prop="totalScore" width="100">
        <template slot-scope="scope">
          <span :class="scoreClass(scope.row.totalScore)">{{ formatScore(scope.row.totalScore) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="面试结束时间" align="center" prop="endTime" width="180" />
      <el-table-column label="操作" align="center" width="140">
        <template slot-scope="scope">
          <el-button size="mini" type="text" icon="el-icon-view" @click="handleView(scope.row)">查看报告</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!listLoading && reportList.length === 0" description="还没有面试报告,先去完成一场面试吧"></el-empty>

    <!-- 报告详情弹窗(与企业端共用组件) -->
    <ReportDetail :visible.sync="showDetail" :report="currentReport" />
  </div>
</template>

<script>
import { listMyReports } from '@/api/aip/report'
import ReportDetail from '@/components/ReportDetail/index.vue'

export default {
  name: 'MyReport',
  components: { ReportDetail },
  data() {
    return {
      listLoading: true,
      reportList: [],
      showDetail: false,
      currentReport: null
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getList() {
      this.listLoading = true
      listMyReports().then(response => {
        this.reportList = response.data || []
        this.listLoading = false
      }).catch(() => {
        this.listLoading = false
      })
    },
    handleView(row) {
      this.currentReport = row
      this.showDetail = true
    },
    levelName(level) {
      const map = { 1: '实习生', 2: '初级', 3: '中级', 4: '高级' }
      return map[level] || '未知'
    },
    formatScore(score) {
      if (score == null) return '—'
      return Number(score).toFixed(1)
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
.score-good { color: #67c23a; font-weight: bold; }
.score-mid { color: #e6a23c; font-weight: bold; }
.score-low { color: #f56c6c; font-weight: bold; }
</style>
