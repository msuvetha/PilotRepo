import { useEffect, useRef, useState } from "react";
import "./App.css";
const API = "http://localhost:8080/api";
const keyOf = m => m.chatId || "old:" + m.repoUrl;
async function call(path, body) {
  const res = await fetch(API + path, body && {
    method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body),
  }).catch(() => { throw new Error("Cannot reach the server. Check that the backend is running."); });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || data.message || "Something went wrong");
  return data;
}
const formatLine = (raw, i) => {
  const line = raw.replace(/\*\*|`/g, "").replace(/^\s*#{1,6}\s*/, "").replace(/^\s*\*\s+/, "- ").trim();
  if (!line) return <div key={i} className="gap" />;
  if (line.length < 60 && line.endsWith(":")) return <h4 key={i}>{line.slice(0, -1)}</h4>;
  const item = line.match(/^(-|\d+\.)\s+(.*)/);
  if (item) return <div key={i} className="point"><b>{item[1] === "-" ? "\u2022" : item[1]}</b><span>{item[2]}</span></div>;
  return <p key={i}>{line}</p>;
};

const Answer = ({ text }) => text.split("```").map((part, i) =>
  i % 2 ? <pre key={i}>{part.replace(/^\w*\n/, "")}</pre> : <div key={i}>{part.trim().split("\n").map(formatLine)}</div>);
export default function App() {
  const [theme, setTheme] = useState(localStorage.getItem("theme") || "dark");
  const [url, setUrl] = useState("");
  const [repo, setRepo] = useState("");
  const [repos, setRepos] = useState([]);
  const [history, setHistory] = useState([]);
  const [picked, setPicked] = useState([]);
  const [chatId, setChatId] = useState(() => crypto.randomUUID());
  const [chat, setChat] = useState([]);
  const [question, setQuestion] = useState("");
  const [job, setJob] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [help, setHelp] = useState(false);
  const [dialog, setDialog] = useState(null);
  const confirmBox = (message, value) => new Promise(resolve => setDialog({ message, value, resolve }));
  const closeBox = result => { dialog.resolve(result); setDialog(null); };
  const [names, setNames] = useState(() => JSON.parse(localStorage.getItem("chatNames") || "{}"));
  const current = useRef(chatId);
  const end = useRef(null);
  const running = job && ["FETCHING", "INDEXING"].includes(job.status);
  // History arrives newest first, so the last title written is the first question.
  const chats = new Map();
  history.forEach(m => chats.set(keyOf(m), { ...chats.get(keyOf(m)), id: keyOf(m), repoUrl: m.repoUrl, title: m.question }));
  const fail = e => setError(e.message);
  const loadRepos = () => call("/repositories").then(setRepos).catch(fail);
  const loadHistory = () => call("/history").then(setHistory).catch(fail);
  useEffect(() => { loadRepos(); loadHistory(); }, []);
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    localStorage.setItem("theme", theme);
  }, [theme]);
  useEffect(() => { end.current?.scrollIntoView(); }, [chat, busy]);
  useEffect(() => {
    if (!running) return;
    const timer = setInterval(() => {
      call("/index/status?repoUrl=" + encodeURIComponent(job.repoUrl))
        .then(next => { setJob(next); loadRepos(); }).catch(fail);
    }, 2000);
    return () => clearInterval(timer);
  }, [running, job?.repoUrl]);
  function start(link, id = crypto.randomUUID()) {
    current.current = id;
    setChatId(id); setRepo(link); setUrl(link); setChat([]); setError("");
  }
  async function open(link, id) {
    start(link, id);
    setJob(null);
    try {
      if (id) {
        const saved = await call("/chat?repoUrl=" + encodeURIComponent(link));
        if (current.current === id) setChat(saved.filter(m => keyOf(m) === id));
      }
      const status = await call("/index/status?repoUrl=" + encodeURIComponent(link));
      if (status.status !== "NONE") setJob(status);
    } catch (e) { fail(e); }
  }
  async function rename(c) {
    const name = (await confirmBox("Rename chat", names[c.id] || c.title))?.trim();
    if (!name) return;
    const next = { ...names, [c.id]: name };
    setNames(next);
    localStorage.setItem("chatNames", JSON.stringify(next));
  }

  async function remove(all) {
    if (!await confirmBox(all ? "Delete all chat history?" : "Delete the selected chats?")) return;
    try {
      const ids = history.filter(m => picked.includes(keyOf(m))).map(m => m.id);
      await call(all ? "/history/clear" : "/history/delete", all ? {} : ids);
      if (all || picked.includes(chatId)) start(repo);
      setPicked([]);
      loadHistory();
    } catch (e) { fail(e); }
  }
  async function removeRepo(r) {
    if (!await confirmBox(`Delete ${r.repoName} with its indexed code and chats?`)) return;
    try {
      await call("/repositories/delete", { repoUrl: r.repoUrl });
      if (r.repoUrl === repo) { start(""); setJob(null); }
      setPicked([]);
      loadRepos();
      loadHistory();
    } catch (e) { fail(e); }
  }

  async function index(e) {
    e.preventDefault(); setError("");
    try {
      const next = await call("/index", { repoUrl: url });
      if (next.repoUrl !== repo) start(next.repoUrl);
      setJob(next);
    } catch (err) { fail(err); }
  }
  async function ask(e, preset) {
    e.preventDefault();
    const q = (preset || question).trim(), id = chatId;
    if (!q || !repo || busy) return;
    setBusy(true); setError(""); setQuestion("");
    setChat(c => [...c, { question: q }]);
    try {
      const data = await call("/ask", { repoUrl: repo, question: q, chatId: id });
      if (current.current === id)
        setChat(c => [...c.slice(0, -1), { question: q, answer: data.answer, sources: data.sources }]);
      loadHistory();
    } catch (err) {
      if (current.current === id) { setChat(c => c.slice(0, -1)); setQuestion(q); }
      fail(err);
    } finally { setBusy(false); }
  }
  const send = text => ask({ preventDefault() {} }, text);
  const indexed = useRef("");
  useEffect(() => {
    if (running) indexed.current = job.repoUrl;
    else if (job?.status === "COMPLETED" && indexed.current === repo && !chat.length) {
      indexed.current = "";
      send("What is this project about?");
    }
  }, [job]);

  const percent = job?.total ? Math.floor(job.done * 100 / job.total) : 0;
  return (
    <div className="app">
      <aside>
        <h1>
          <svg width="32" height="32" viewBox="0 0 34 34"><rect width="34" height="34" rx="9" fill="#7565e8" /><path d="M8 16l18-8-7 19-3-8z" fill="#fff" /></svg>
          PilotRepo
        </h1>
        <button onClick={() => start(repo)}>+ New chat</button>
        <h2>Repositories</h2>
        {repos.map(r => (
          <div className="row" key={r.id}>
            <button className={"item" + (r.repoUrl === repo ? " on" : "")} onClick={() => open(r.repoUrl)}>{r.repoName}</button>
            <button className="item" style={{ flex: "none" }} title="Delete repository" disabled={busy || (running && job.repoUrl === r.repoUrl)} onClick={() => removeRepo(r)}>&#10005;</button>
          </div>
        ))}
        <h2>Chat history</h2>
        {!chats.size && <small>No chats yet</small>}
        {[...chats.values()].map(c => (
          <div className="row" key={c.id}>
            <input type="checkbox" aria-label="Select chat" checked={picked.includes(c.id)}
              onChange={() => setPicked(p => p.includes(c.id) ? p.filter(x => x !== c.id) : [...p, c.id])} />
            <button className={"item" + (c.id === chatId ? " on" : "")} title={c.repoUrl} onClick={() => open(c.repoUrl, c.id)}>{names[c.id] || c.title}</button>
            <button className="item" style={{ flex: "none" }} title="Rename chat" onClick={() => rename(c)}>&#9998;</button>
          </div>
        ))}
        {chats.size > 0 && <div className="row">
          <button disabled={!picked.length || busy} onClick={() => remove(false)}>Delete selected</button>
          <button disabled={busy} onClick={() => remove(true)}>Clear all</button>
        </div>}
        <footer>&copy; 2026 Suvetha. All rights reserved.</footer>
      </aside>
      <main>
        <div className="bar">
          <form onSubmit={index}>
            <input value={url} onChange={e => setUrl(e.target.value)} placeholder="https://github.com/owner/repository" />
            <button disabled={!url.trim() || running}>{running ? "Indexing" : "Index repository"}</button>
          </form>
          <button onClick={() => setHelp(true)}>How to use</button>
          <button onClick={() => setTheme(theme === "dark" ? "light" : "dark")}>{theme === "dark" ? "Light mode" : "Dark mode"}</button>
        </div>
        {job && <div className="note">
          <span>{job.message}</span>
          {running && <><progress value={percent} max="100" /><b>{percent}%</b></>}
        </div>}
        {error && <div className="note" role="alert">{error}</div>}
        <div className="chat">
          {!chat.length && <p>{repo ? "Try asking: What is this project about?" : "Paste a GitHub link above to begin."}</p>}
          {chat.map((m, i) => (
            <div key={i}>
              <div className="q">{m.question} <button className="item" title="Edit and send again" onClick={() => setQuestion(m.question)}>&#9998;</button></div>
              {m.answer && <div className="a">
                <Answer text={m.answer} />
                {m.sources?.length > 0 && <div className="src">Source files
                  {[...new Set(m.sources.map(s => s.filePath))].map(p =>
                    <a key={p} href={`${repo}/blob/HEAD/${p}`} target="_blank" rel="noreferrer">{p}</a>)}
                </div>}
              </div>}
            </div>
          ))}
          {busy && <p>Reading the code...</p>}
          <div ref={end} />
        </div>
        {repo && !busy && <div className="chips">
          {["What is this project about?", "Show the architecture as a flowchart", "Explain what each file does", "Trace how a request flows", "How do I run this project?"]
            .filter(s => !chat.some(m => m.question === s)).slice(0, chat.length ? 3 : 4)
            .map(s => <button type="button" key={s} onClick={() => send(s)}>{s}</button>)}
        </div>}
        <form className="ask" onSubmit={ask}>
          <input value={question} onChange={e => setQuestion(e.target.value)} placeholder="Ask about this repository" />
          <button disabled={busy || !repo || !question.trim()}>Send</button>
        </form>
      </main>
      {dialog && <div className="overlay">
        <form className="help" onSubmit={e => { e.preventDefault(); closeBox(dialog.value ?? true); }}>
          <p>{dialog.message}</p>
          {dialog.value !== undefined && <input autoFocus value={dialog.value} onChange={e => setDialog({ ...dialog, value: e.target.value })} />}
          <div className="actions">
            <button type="button" onClick={() => closeBox(null)}>Cancel</button>
            <button>OK</button>
          </div>
        </form>
      </div>}
      {help && <div className="overlay" onClick={() => setHelp(false)}>
        <div className="help" onClick={e => e.stopPropagation()}>
          <h3>How to use PilotRepo</h3>
          <ol>
            <li>Paste a public GitHub link at the top and click Index repository.</li>
            <li>Wait for the progress bar to finish.</li>
            <li>Type a question and click Send.</li>
            <li>Click New chat to start a fresh conversation.</li>
            <li>Tick chats on the left to delete them, or use Clear all.</li>
          </ol>
          <button onClick={() => setHelp(false)}>Got it</button>
        </div>
      </div>}
    </div>
  );
}