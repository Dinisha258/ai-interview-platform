<template>
  <el-dialog title="面试评估报告" :visible.sync="dialogVisible" width="780px" append-to-body @open="renderChart" @close="disposeChart">
    <div v-if="report" class="report-body">
      <!-- 上半部分:综合得分 + 雷达图 -->
      <div class="top-row">
        <div class="score-block">
          <div class="score-label">综合得分</div>
          <div class="score-value">{{ displayScore }}</div>
          <el-tag :type="scoreTagType" size="small">{{ scoreLevel }}</el-tag>
        </div>
        <div ref="radarChart" class="radar-chart"></div>
      </div>

      <!-- 下半部分:亮点 / 薄弱点 / 建议 -->
      <div class="detail-cards">
        <div class="detail-card highlight-card">
          <div class="card-title"><i class="el-icon-star-on"></i> 面试亮点</div>
          <div class="card-text">{{ report.highlights || '暂无' }}</div>
        </div>
        <div class="detail-card weakness-card">
          <div class="card-title"><i class="el-icon-warning-outline"></i> 核心薄弱点</div>
          <div class="card-text">{{ report.weaknesses || '暂无' }}</div>
        </div>
        <div class="detail-card advice-card">
          <div class="card-title"><i class="el-icon-medal"></i> 学习建议</div>
          <div class="card-text">{{ report.learningAdvice || '暂无' }}</div>
        </div>
      </div>
    </div>
    <div slot="footer" class="dialog-footer">
      <el-button type="primary" @click="dialogVisible = false">知道了</el-button>
    </div>
  </el-dialog>
</template>

<script>
import * as echarts from 'echarts'

export default {
  name: 'ReportDetail',
  props: {
    // 报告数据对象
    report: {
      type: Object,
      default: null
    },
    // 弹窗显示状态(配合 .sync 修饰符)
    visible: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      chart: null
    }
  },
  computed: {
    dialogVisible: {
      get() {
        return this.visible
      },
      set(val) {
        this.$emit('update:visible', val)
      }
    },
    displayScore() {
      if (!this.report || this.report.totalScore == null) return '—'
      return Number(this.report.totalScore).toFixed(1)
    },
    scoreLevel() {
      const s = Number((this.report && this.report.totalScore) || 0)
      if (s >= 90) return '优秀'
      if (s >= 80) return '良好'
      if (s >= 70) return '中等'
      if (s >= 60) return '及格'
      return '待加强'
    },
    scoreTagType() {
      const s = Number((this.report && this.report.totalScore) || 0)
      if (s >= 80) return 'success'
      if (s >= 60) return 'warning'
      return 'danger'
    }
  },
  methods: {
    // 解析后端存的雷达图JSON字符串 {"专业知识":85, ...}
    parseRadar() {
      try {
        const radar = JSON.parse(this.report.radarDimensions || '{}')
        return radar && typeof radar === 'object' ? radar : {}
      } catch (e) {
        console.warn('雷达图数据解析失败', e)
        return {}
      }
    },

    renderChart() {
      this.$nextTick(() => {
        const radar = this.parseRadar()
        const names = Object.keys(radar)
        const values = Object.values(radar).map(v => Number(v) || 0)

        // 弹窗刚打开时可能尺寸未就绪,销毁重建最稳
        this.disposeChart()
        this.chart = echarts.init(this.refsSafe())
        this.chart.setOption({
          radar: {
            indicator: names.map(name => ({ name, max: 100 })),
            radius: '62%',
            axisName: {
              color: '#303133',
              fontSize: 13
            },
            splitArea: {
              areaStyle: {
                color: ['#fff', '#f7f9fc', '#fff', '#f7f9fc', '#fff']
              }
            }
          },
          series: [{
            type: 'radar',
            symbolSize: 6,
            data: [{
              value: values,
              name: '能力评估',
              lineStyle: { width: 2, color: '#409EFF' },
              itemStyle: { color: '#409EFF' },
              areaStyle: { color: 'rgba(64, 158, 255, 0.25)' }
            }]
          }],
          tooltip: {
            formatter: params => {
              const d = params.value || []
              return names.map((n, i) => `${n}: ${d[i]}`).join('<br/>')
            }
          }
        })
      })
    },

    refsSafe() {
      return this.$refs.radarChart
    },

    disposeChart() {
      if (this.chart) {
        this.chart.dispose()
        this.chart = null
      }
    }
  },
  beforeDestroy() {
    this.disposeChart()
  }
}
</script>

<style scoped>
.top-row {
  display: flex;
  align-items: center;
  margin-bottom: 16px;
}

.score-block {
  width: 160px;
  text-align: center;
  flex-shrink: 0;
}

.score-label {
  font-size: 14px;
  color: #909399;
  margin-bottom: 8px;
}

.score-value {
  font-size: 48px;
  font-weight: bold;
  color: #303133;
  line-height: 1.2;
  margin-bottom: 8px;
}

.radar-chart {
  flex: 1;
  height: 280px;
}

.detail-cards {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-card {
  border-radius: 8px;
  padding: 12px 16px;
}

.card-title {
  font-weight: bold;
  font-size: 14px;
  margin-bottom: 8px;
}

.card-text {
  font-size: 13px;
  color: #606266;
  line-height: 1.8;
  white-space: pre-wrap;
}

.highlight-card {
  background: #f0f9eb;
  border-left: 4px solid #67c23a;
}

.highlight-card .card-title { color: #67c23a; }

.weakness-card {
  background: #fdf6ec;
  border-left: 4px solid #e6a23c;
}

.weakness-card .card-title { color: #e6a23c; }

.advice-card {
  background: #ecf5ff;
  border-left: 4px solid #409eff;
}

.advice-card .card-title { color: #409eff; }
</style>
