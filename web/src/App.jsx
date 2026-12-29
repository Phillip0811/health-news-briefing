import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react';
import { flushSync } from 'react-dom';
import Filters from './components/Filters.jsx';
import Hero from './components/Hero.jsx';
import Icon from './components/Icon.jsx';
import Segmented from './components/Segmented.jsx';
import Silk from './components/Silk.jsx';
import { MiniPlayer, Player } from './components/Player.jsx';
import SavedPanel from './components/SavedPanel.jsx';
import Story from './components/Story.jsx';
import Toast from './components/Toast.jsx';
import { groupOf, matchesDept } from './lib/groups.js';
import { centerOn, rearrangeCards, recordCards, scrollBehavior, slidePanel, spinIn, switchTheme } from './lib/motion.js';
import { createSync } from './lib/sync.js';
import { createTopicStore } from './lib/topics.js';
import { useBriefingAudio } from './lib/useBriefingAudio.js';

const THEME_KEY = 'health20_theme_v2';
const STILL_KEY = 'health20_still_background_v1';
const FOLLOW_PAUSE_MS = 8000;

function useToast() {
  const [toast, setToast] = useState(null);
  const timer = useRef(null);
  const show = useCallback((text, action) => {
    clearTimeout(timer.current);
    setToast({ text, action });
    timer.current = setTimeout(() => setToast(null), action ? 6000 : 2600);
  }, []);
  const close = useCallback(() => setToast(null), []);
  return [toast, show, close];
}

function useTheme() {
  const [theme, setTheme] = useState(() => document.documentElement.dataset.theme);
  useLayoutEffect(() => {
    document.documentElement.dataset.theme = theme;
    document.querySelector('meta[name="theme-color"]').content = theme === 'dark' ? '#17181c' : '#d2e5ff';
  }, [theme]);
  const toggle = (e) => {
    const next = theme === 'dark' ? 'light' : 'dark';
    localStorage.setItem(THEME_KEY, next);
    switchTheme(e.currentTarget, () => flushSync(() => setTheme(next)));
  };
  return [theme, toggle];
}

export default function App({ briefing }) {
  const { articles, departments, date } = briefing;
  const [toast, showToast, closeToast] = useToast();
  const [theme, toggleTheme] = useTheme();
  const [tab, setTab] = useState('daily');
  const [still, setStill] = useState(() => localStorage.getItem(STILL_KEY) === '1');
  const [filter, applyFilter] = useState({ minStars: 1, dept: 'all', query: '' });
  const [syncOpen, setSyncOpen] = useState(false);
  const [followPaused, setFollowPaused] = useState(false);
  const [playerInView, setPlayerInView] = useState(true);
  const playerRef = useRef(null);
  const syncInputRef = useRef(null);
  const pauseTimer = useRef(null);
  const dailyRef = useRef(null);
  const themeIconRef = useRef(null);
  const libraryRef = useRef(null);
  const cardsBefore = useRef(null);

  const [store] = useState(() => createTopicStore({ departments, today: date }));
  const [sync] = useState(() => createSync(store, showToast));
  const saved = useSyncExternalStore(store.subscribe, store.getSnapshot);
  const syncStatus = useSyncExternalStore(sync.subscribe, sync.getSnapshot);

  const audio = useBriefingAudio({
    date,
    timelineGeneratedAt: briefing.timeline_generated_at,
    enabled: briefing.has_audio,
    onNotice: showToast,
  });
  const { rank: activeRank, jumpTo } = audio;

  useEffect(() => { sync.syncNow(false); }, [sync]);
  useEffect(() => { spinIn(themeIconRef.current); }, [theme]);

  useEffect(() => {
    if (!playerRef.current) return undefined;
    const io = new IntersectionObserver(([entry]) => setPlayerInView(entry.isIntersecting));
    io.observe(playerRef.current);
    return () => io.disconnect();
  }, []);

  const visible = useMemo(() => {
    const q = filter.query.trim().toLowerCase();
    return articles.filter((a) =>
      a.stars >= filter.minStars &&
      matchesDept(a, filter.dept) &&
      (!q || `${a.title_zh} ${a.title_original} ${a.source}`.toLowerCase().includes(q)));
  }, [articles, filter]);

  const setFilter = useCallback((next) => {
    cardsBefore.current = recordCards(dailyRef.current);
    applyFilter(next);
  }, []);
  useLayoutEffect(() => {
    if (cardsBefore.current) rearrangeCards(dailyRef.current, cardsBefore.current);
    cardsBefore.current = null;
  }, [visible]);

  // 手機分頁依方向滑入
  const shownTab = useRef(tab);
  useLayoutEffect(() => {
    if (shownTab.current === tab) return;
    shownTab.current = tab;
    const mobile = !libraryRef.current.offsetParent || !dailyRef.current.offsetParent;
    if (mobile) slidePanel(tab === 'saved' ? libraryRef.current : dailyRef.current, tab === 'saved' ? 1 : -1);
  }, [tab]);

  // 播報跟隨：換則時捲到該則；手動捲動後暫停 8 秒
  const scrollToRank = useCallback((rank) => {
    const el = document.getElementById(`story-${rank}`);
    if (el?.offsetParent) centerOn(el);
  }, []);
  const resumeFollow = useCallback(() => {
    clearTimeout(pauseTimer.current);
    setFollowPaused(false);
  }, []);

  const pausedRef = useRef(false);
  pausedRef.current = followPaused;
  useEffect(() => {
    if (activeRank === null) return undefined;
    if (!pausedRef.current) scrollToRank(activeRank);
    const onManualScroll = () => {
      setFollowPaused(true);
      clearTimeout(pauseTimer.current);
      pauseTimer.current = setTimeout(() => setFollowPaused(false), FOLLOW_PAUSE_MS);
    };
    window.addEventListener('wheel', onManualScroll, { passive: true });
    window.addEventListener('touchmove', onManualScroll, { passive: true });
    return () => {
      window.removeEventListener('wheel', onManualScroll);
      window.removeEventListener('touchmove', onManualScroll);
    };
  }, [activeRank, scrollToRank]);

  const updateTopic = useCallback((link, patch) => {
    if (!store.update(link, patch)) return;
    sync.schedule();
    if (patch.deptId) showToast(`已改到「${store.deptName(patch.deptId)}」`);
  }, [showToast, store, sync]);
  const changeDept = useCallback((link, deptId) => updateTopic(link, { deptId }), [updateTopic]);
  const removeTopic = useCallback((link) => {
    const item = store.getSnapshot()[link];
    store.remove(link);
    sync.schedule();
    showToast('已從選題庫移除', {
      label: '復原',
      run: () => {
        store.importBackup({ [link]: item });
        sync.schedule();
      },
    });
  }, [showToast, store, sync]);
  const toggleTopic = useCallback((article, deptId) => {
    if (store.getSnapshot()[article.link]) {
      removeTopic(article.link);
      return;
    }
    store.add(article, deptId);
    navigator.vibrate?.(8);
    sync.schedule();
    showToast(`已收入「${store.deptName(deptId)}」`);
  }, [removeTopic, showToast, store, sync]);
  const jump = useCallback((rank) => {
    resumeFollow();
    if (jumpTo(rank)) scrollToRank(rank);
  }, [jumpTo, resumeFollow, scrollToRank]);

  const openSaved = () => {
    setTab('saved');
    sync.syncNow(false);
  };
  const openSync = () => {
    openSaved();
    setSyncOpen(true);
    requestAnimationFrame(() => {
      syncInputRef.current?.focus({ preventScroll: true });
      syncInputRef.current?.scrollIntoView({ block: 'center', behavior: scrollBehavior() });
    });
  };

  const selectGroup = (dept) => {
    setFilter((f) => ({ ...f, dept }));
    setTab('daily');
    dailyRef.current.scrollIntoView({ behavior: scrollBehavior(), block: 'start' });
  };

  const active = activeRank === null ? null : articles.find((a) => a.rank === activeRank);
  const activeHidden = activeRank !== null && !visible.some((a) => a.rank === activeRank);
  const playerProps = { audio, topN: briefing.audio_top_n, title: active?.title_zh, hidden: activeHidden };

  return (
    <div className="page" data-tab={tab} data-playing={audio.playing || undefined}>
      <div className="stage">
        <Silk date={date} theme={theme} playing={audio.playing} still={still} />
        <nav className="topbar" aria-label="頁面工具">
          <span className="brand">健康2.0</span>
          <button type="button" className="sync-badge" data-tone={syncStatus.tone} onClick={openSync}>{syncStatus.text}</button>
          <button
            type="button" className="icon-btn" aria-label={still ? '開啟背景動態' : '停止背景動態'} title={still ? '開啟背景動態' : '停止背景動態'}
            onClick={() => { localStorage.setItem(STILL_KEY, still ? '0' : '1'); setStill(!still); }}
          ><Icon name={still ? 'waveOff' : 'wave'} /></button>
          <button type="button" className="icon-btn" onClick={toggleTheme} aria-label={theme === 'dark' ? '切換為亮色' : '切換為暗色'}>
            <span ref={themeIconRef} className="icon-spin"><Icon name={theme === 'dark' ? 'sun' : 'moon'} /></span>
          </button>
        </nav>
        <Hero briefing={briefing} activeGroup={active && groupOf(active.suggested_department_id)} selected={filter.dept} onSelect={selectGroup}>
          {briefing.has_audio && <Player ref={playerRef} {...playerProps} />}
        </Hero>
      </div>

      <Segmented
        className="tabs" label="切換今日新聞與選題庫" value={tab}
        onChange={(next) => (next === 'saved' ? openSaved() : setTab(next))}
        options={[
          { value: 'daily', label: '今日新聞', count: articles.length },
          { value: 'saved', label: '選題庫', count: Object.keys(saved).length, countProps: { 'data-library-count': true } },
        ]}
      />

      <div className="columns">
        <main className="daily" ref={dailyRef}>
          <Filters value={filter} onChange={setFilter} counts={briefing.star_counts} departments={departments} shown={visible.length} />
          {visible.map((item, i) => (
            <Story
              key={item.link || item.rank} item={item} lead={i === 0} departments={departments}
              savedDeptId={saved[item.link]?.deptId} isNow={activeRank === item.rank}
              canJump={audio.hasTimeline && item.rank <= briefing.audio_top_n}
              onToggle={toggleTopic} onDept={changeDept} onJump={jump}
            />
          ))}
          {visible.length === 0 && (
            <div className="empty">
              <p>沒有符合條件的新聞。</p>
              <button type="button" className="btn" onClick={() => setFilter({ minStars: 1, dept: 'all', query: '' })}>清除篩選</button>
            </div>
          )}
        </main>
        <aside className="library" ref={libraryRef}>
          <SavedPanel
            store={store} saved={saved} departments={departments} today={date} insights={briefing.preference_insights}
            sync={sync} syncStatus={syncStatus} syncOpen={syncOpen} onSyncOpen={setSyncOpen} syncInputRef={syncInputRef}
            onUpdate={updateTopic} onRemove={removeTopic} onToast={showToast}
          />
        </aside>
      </div>

      <footer className="footer">
        <p>僅彙整各媒體公開標題、簡短摘要與原文連結，點標題會以新分頁開啟原文。</p>
        <a href="today.json" target="_blank" rel="noopener noreferrer">today.json</a>
      </footer>

      {briefing.has_audio && (
        <MiniPlayer {...playerProps} showBar={!playerInView} showReturn={followPaused && activeRank !== null && !activeHidden} onReturn={() => { resumeFollow(); scrollToRank(activeRank); }} />
      )}
      {briefing.has_audio && <><audio {...audio.introProps} /><audio {...audio.mainProps} /></>}
      <Toast toast={toast} onClose={closeToast} />
    </div>
  );
}
