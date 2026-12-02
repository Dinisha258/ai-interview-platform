<template>
  <div class="aip-config">
    <!-- 面试配置:岗位 / 题库 / 知识库 三合一页(简化栏目,功能不变) -->
    <el-tabs v-model="activeTab" class="config-tabs">
      <el-tab-pane label="岗位管理" name="position">
        <position-view />
      </el-tab-pane>
      <el-tab-pane label="题库管理" name="question">
        <question-view />
      </el-tab-pane>
      <el-tab-pane label="知识库文档" name="doc">
        <doc-view />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script>
import PositionView from '@/views/aip/position/index.vue'
import QuestionView from '@/views/aip/question/index.vue'
import DocView from '@/views/aip/doc/index.vue'

export default {
  name: 'AipConfig',
  components: { PositionView, QuestionView, DocView },
  data() {
    return {
      activeTab: 'position'
    }
  }
}
</script>

<style scoped>
.aip-config {
  background: #fff;
  border-radius: 4px;
  padding: 4px 16px 16px;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.06);
}

.aip-config >>> .el-tabs__header {
  margin: 14px 0 4px;
}

/* 子页面自带 app-container 内边距,这里收紧避免双层留白 */
.aip-config >>> .app-container {
  padding-top: 8px;
}
</style>
