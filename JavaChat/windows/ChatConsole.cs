using System;
using System.Collections.Concurrent;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

public static class ChatConsole
{
    private const int StandardOutputHandle = -11;
    private const uint ProcessedOutput = 0x0001;
    private const uint VirtualTerminalOutput = 0x0004;
    private const string ClearLine = "\r\u001b[2K";
    private static readonly Encoding Utf8 = new UTF8Encoding(false);

    [DllImport("kernel32.dll")]
    private static extern IntPtr GetStdHandle(int id);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool GetConsoleMode(IntPtr handle, out uint mode);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool SetConsoleMode(IntPtr handle, uint mode);

    public static int Run(string projectPath, string host)
    {
        host = (host ?? string.Empty).Trim();
        while (Uri.CheckHostName(host) == UriHostNameType.Unknown)
        {
            Console.Write("IP: ");
            host = Console.ReadLine();
            if (host == null)
                return 1;
            host = host.Trim();
        }

        // Enable the escape sequences used to clear and redraw only the prompt row.
        IntPtr output = GetStdHandle(StandardOutputHandle);
        uint originalMode;
        if (!GetConsoleMode(output, out originalMode) ||
            !SetConsoleMode(output, originalMode | ProcessedOutput | VirtualTerminalOutput))
        {
            Console.Error.WriteLine("Open StartWindowsClient.bat in a Windows console window with ANSI support.");
            return 1;
        }

        try
        {
            Console.OutputEncoding = Utf8;
            return RunClient(projectPath, host);
        }
        finally
        {
            SetConsoleMode(output, originalMode);
        }
    }

    private static int RunClient(string projectPath, string host)
    {
        var lines = new ConcurrentQueue<string>();
        var launch = new ProcessStartInfo
        {
            FileName = "java.exe",
            Arguments = "-Dchat.console.bridge=true -Dchat.console.guest=true -cp build ChatClient " + host,
            WorkingDirectory = projectPath,
            UseShellExecute = false,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Utf8,
            StandardErrorEncoding = Utf8,
            CreateNoWindow = true
        };

        using (var client = new Process { StartInfo = launch })
        {
            client.OutputDataReceived += delegate(object sender, DataReceivedEventArgs entry)
            {
                if (entry.Data != null)
                    lines.Enqueue(entry.Data);
            };
            client.ErrorDataReceived += delegate(object sender, DataReceivedEventArgs entry)
            {
                if (entry.Data != null)
                    lines.Enqueue(entry.Data);
            };
            client.Start();

            try
            {
                client.BeginOutputReadLine();
                client.BeginErrorReadLine();
                // Windows PowerShell uses .NET Framework. Write UTF-8 directly to the pipe.
                var input = new StreamWriter(client.StandardInput.BaseStream, Utf8) { AutoFlush = true };
                RenderUntilExit(client, input, lines);
                return client.ExitCode;
            }
            finally
            {
                try
                {
                    if (!client.HasExited)
                        client.Kill();
                }
                catch (InvalidOperationException) { }
                catch (Win32Exception)
                {
                    if (!client.HasExited)
                        throw;
                }
            }
        }
    }

    private static void RenderUntilExit(Process client, TextWriter input, ConcurrentQueue<string> lines)
    {
        var draft = new Draft();
        bool acceptingInput = true;
        bool promptVisible = false;
        int previousWidth = 0;

        try
        {
            while (!client.HasExited)
            {
                string incoming;
                bool changed = false;

                // Only this loop writes to the terminal. Clear the editable row before printing.
                // Bound each batch so the keyboard still gets serviced during a burst of messages.
                for (int i = 0; i < 64 && lines.TryDequeue(out incoming); i++)
                {
                    if (promptVisible)
                    {
                        Console.Write(ClearLine);
                        promptVisible = false;
                    }
                    Console.WriteLine(incoming);
                    changed = true;
                }

                if (acceptingInput && Console.KeyAvailable)
                {
                    ConsoleKeyInfo key = Console.ReadKey(true);
                    if (key.Key == ConsoleKey.Enter)
                    {
                        string message = draft.Submit();
                        try
                        {
                            input.WriteLine(message);
                            acceptingInput = !message.Trim().Equals("/quit", StringComparison.OrdinalIgnoreCase);
                        }
                        catch (IOException)
                        {
                            // The Java client has closed its input pipe.
                            acceptingInput = false;
                        }
                    }
                    else
                    {
                        draft.Edit(key);
                    }
                    changed = true;
                }

                int width = Console.WindowWidth;
                if (acceptingInput && (!promptVisible || changed || width != previousWidth))
                {
                    Console.Write(draft.Paint(width));
                    promptVisible = true;
                    previousWidth = width;
                }
                else if (!acceptingInput && promptVisible)
                {
                    Console.Write(ClearLine);
                    promptVisible = false;
                }

                if (!changed)
                    Thread.Sleep(15);
            }

            // The parameterless wait also waits for both output readers to finish.
            client.WaitForExit();
        }
        finally
        {
            if (promptVisible)
                Console.Write(ClearLine);

            string remaining;
            while (lines.TryDequeue(out remaining))
                Console.WriteLine(remaining);
        }
    }

    private sealed class Draft
    {
        private readonly StringBuilder text = new StringBuilder();
        private int cursor;

        public string Submit()
        {
            string value = text.ToString();
            text.Clear();
            cursor = 0;
            return value;
        }

        public void Edit(ConsoleKeyInfo key)
        {
            switch (key.Key)
            {
                case ConsoleKey.LeftArrow:
                    if (cursor > 0) cursor = Previous(cursor);
                    break;
                case ConsoleKey.RightArrow:
                    if (cursor < text.Length) cursor = Next(cursor);
                    break;
                case ConsoleKey.Home:
                    cursor = 0;
                    break;
                case ConsoleKey.End:
                    cursor = text.Length;
                    break;
                case ConsoleKey.Backspace:
                    if (cursor > 0)
                    {
                        int start = Previous(cursor);
                        text.Remove(start, cursor - start);
                        cursor = start;
                    }
                    break;
                case ConsoleKey.Delete:
                    if (cursor < text.Length) text.Remove(cursor, Next(cursor) - cursor);
                    break;
                default:
                    if (!char.IsControl(key.KeyChar))
                    {
                        text.Insert(cursor, key.KeyChar);
                        cursor++;
                    }
                    break;
            }
        }

        public string Paint(int width)
        {
            // Keep the draft on one terminal row. Show the portion around the cursor.
            int available = Math.Max(0, width - 4);
            int start = cursor;
            int end = cursor;

            while (start > 0)
            {
                int nextStart = Previous(start);
                int columns = Columns(nextStart);
                if (columns > available) break;
                available -= columns;
                start = nextStart;
            }
            while (end < text.Length)
            {
                int columns = Columns(end);
                if (columns > available) break;
                available -= columns;
                end = Next(end);
            }

            return ClearLine + "> " + text.ToString(start, cursor - start) + "\u001b7"
                + text.ToString(cursor, end - cursor) + "\u001b8";
        }

        private int Previous(int index)
        {
            int position = index - 1;
            return position > 0 && char.IsSurrogatePair(text[position - 1], text[position])
                ? position - 1 : position;
        }

        private int Next(int index)
        {
            return index + 1 < text.Length && char.IsSurrogatePair(text[index], text[index + 1])
                ? index + 2 : index + 1;
        }

        private int Columns(int index)
        {
            // ASCII, Latin and Cyrillic occupy one column. Reserve two for wider glyphs.
            return text[index] < '\u0800' ? 1 : 2;
        }
    }
}
