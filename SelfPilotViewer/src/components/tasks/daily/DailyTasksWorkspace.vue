<template>
  <section class="daily-tasks-workspace">
    <div class="daily-tasks-list-column"><slot name="list" /></div>
    <aside class="daily-tasks-context-column"><slot name="context" /></aside>
  </section>
</template>
