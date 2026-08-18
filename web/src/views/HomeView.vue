<template>
  <el-container class="home">
    <el-header class="header">
      <span class="title">问题闭环管理系统</span>
    </el-header>
    <el-main>
      <el-empty description="底座就绪：登录与业务页面在后续阶段落地" />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
</script>

<style scoped>
.home {
  height: 100%;
}
.header {
  display: flex;
  align-items: center;
  border-bottom: 1px solid var(--el-border-color-light);
}
.title {
  font-size: 18px;
  font-weight: 600;
}
</style>
