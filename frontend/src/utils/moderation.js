import rules from '../../../backend/src/main/resources/content-risk-rules.json' with { type: 'json' }

function compactText(input) {
  return input.normalize('NFKC').toLowerCase().replace(/[\s\p{Z}\p{Cf}\-_·•]/gu, '')
}

function matchingGroups(groups, compact) {
  return Object.entries(groups).filter(([, patterns]) => patterns.some(pattern => new RegExp(pattern, 'u').test(compact))).map(([name]) => name)
}

export function sexualRisk(input) {
  const compact = compactText(input)
  return matchingGroups(rules.softPatterns, compact).length > 0 ||
    matchingGroups(rules.hardPatterns, compact).length > 0 ||
    rules.hardWords.sexualPolitical.some(word => compact.includes(word))
}

export function softRiskTerms(input) {
  const compact = compactText(input)
  return [...rules.softWords.filter(word => compact.includes(word)), ...matchingGroups(rules.softPatterns, compact)]
}

export function assessMessage(input) {
  const normalized = input.normalize('NFKC').toLowerCase().replace(/[\s\p{Z}\p{Cf}]/gu, '')
  const compact = normalized.replace(/[-_·•]/g, '')
  const phone = /(^|[^0-9])(?:\+?86)?1[3-9][0-9]{9}(?![0-9])/.test(compact)
  const link = /(?:https?:\/\/|www\.|(?:^|[^a-z0-9])(?:[a-z0-9-]+\.)+(?:com|cn|net|org|edu|io)(?![a-z0-9]))/i.test(normalized)
  const account = /(?:微信|威信|薇信|wechat|weixin|(?:^|[^a-z])wx|扣扣|qq|手机号?|电话|联系号码)[:：号码是为=加+\s-]*[a-z0-9_-]{3,}/i.test(normalized)
  const bareQq = /^[1-9][0-9]{6,11}$/.test(normalized)
  const hard = phone || link || account || bareQq || Object.values(rules.hardWords).flat().some(word => compact.includes(word)) ||
    matchingGroups(rules.hardPatterns, compact).length > 0
  return { hard, soft: softRiskTerms(input).length > 0 }
}
