package cn.m8.wsscan;

/** Local inspector copy only. Name and effect may have different coverage. */
final class BattleText {
 final String name,note,heading,effect;

 BattleText(boolean ja,String id,String zhName,String tw,String title,String zh,String ai,String jp){
  String cn=zhName.isEmpty()?tw:zhName;
  if(ja&&!title.isEmpty()){name=title;note="";}
  else if(!cn.isEmpty()){name=cn;note=ja?"原名未収録 · 中国語名を表示":"";}
  else if(!title.isEmpty()){name=title;note="暂无中文名 · 显示日文原名";}
  else{name=id;note=ja?"名称未収録 · 番号を表示":"暂无卡名 · 显示卡号";}

  if(ja&&!jp.isEmpty()){heading="カードテキスト";effect=jp;}
  else if(!zh.isEmpty()){heading=ja?"原文未収録 · 中国語訳を表示":"卡牌效果";effect=zh;}
  else if(!ai.isEmpty()){heading=ja?"原文未収録 · 中国語の機械翻訳":"卡牌效果 · 机译参考";effect=ai;}
  else if(!jp.isEmpty()){heading="暂无译文 · 显示日文原文";effect=jp;}
  else{heading=ja?"カードテキスト":"卡牌效果";effect=ja?"テキスト未収録":"暂无效果文本";}
 }

 // Without a CPK base pack, only a training label is available, not a Japanese title.
 BattleText(boolean ja,String label,String summary){
  name=label;note=ja?"原名未収録 · 中国語の練習名":"练习简称 · 非正式卡名";
  heading=ja?"原文未収録 · 中国語の練習メモ":"暂无卡文 · 练习提示";
  effect=summary;
 }
}
