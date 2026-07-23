<script setup lang="ts">
import { ChevronDown, ChevronRight } from 'lucide-vue-next'
import { ref } from 'vue'

const props = defineProps<{ label: string; count: number; collapsedByDefault?: boolean; tone?: string }>()
const collapsed = ref(Boolean(props.collapsedByDefault))
</script>

<template>
  <section class="daily-task-group" :class="tone ? `tone-${tone}` : ''">
    <button class="daily-task-group-header" type="button" :aria-expanded="!collapsed" @click="collapsed = !collapsed">
      <span><ChevronRight v-if="collapsed" :size="16" /><ChevronDown v-else :size="16" /><strong>{{ label }}</strong><em>{{ count }}</em></span>
    </button>
    <div v-if="!collapsed" class="daily-task-group-items"><slot /></div>
  </section>
</template>
