<script setup lang="ts">
defineProps<{ moduleName: string; owner: string; milestone: string }>()
</script>

<template>
  <section class="section placeholder-page">
    <div class="container placeholder-card">
      <div class="placeholder-index">待分工</div>
      <p class="eyebrow">Reserved module</p>
      <h1>{{ moduleName }}</h1>
      <p>路由、导航与接口契约已经预留。该模块暂不填充伪业务，方便对应成员基于 OpenAPI 独立完成。</p>
      <dl>
        <div><dt>建议负责范围</dt><dd>{{ owner }}</dd></div>
        <div><dt>计划里程碑</dt><dd>{{ milestone }}</dd></div>
        <div><dt>接口依据</dt><dd>docs/前置设计/openapi.yaml</dd></div>
      </dl>
      <RouterLink class="button button-ghost" to="/">返回首页</RouterLink>
    </div>
  </section>
</template>
