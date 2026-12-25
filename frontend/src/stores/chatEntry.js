import { ref } from 'vue'

// 仅跨页面传递一次，不把提问写进 URL，刷新也不会重复发送。
export const chatEntry = ref(null)
export const examples = ['WB-08 焊接温度是多少？', '底部填充胶怎么涂？', '如何建立程式？']
