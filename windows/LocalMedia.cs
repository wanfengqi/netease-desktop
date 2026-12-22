using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.IO;
using System.Text.RegularExpressions;
using Microsoft.Web.WebView2.Core;

sealed class LocalMedia {
    readonly string covers, oldCovers;
    public readonly Dictionary<string,string> Files = new Dictionary<string,string>();
    static readonly Regex coverName = new Regex(@"^[a-f0-9]{64}\.jpg$");
    static readonly Dictionary<string,string> formats = new Dictionary<string,string>(StringComparer.OrdinalIgnoreCase) {
        {".mp3","mpeg"}, {".flac","flac"}, {".wav","wav"}, {".m4a","mp4"}, {".mp4","mp4"},
        {".ogg","ogg"}, {".opus","ogg"}, {".webm","webm"}, {".aac","aac"}, {".ape","ape"}, {".wma","x-ms-wma"}
    };
    public LocalMedia(string data, string previous) {
        covers = Path.Combine(data, "covers");
        oldCovers = Path.Combine(previous, "covers");
    }
    public void Thumbnail(string name, string bytes) {
        if (!coverName.IsMatch(name) || bytes.Length > 22369624) throw new InvalidDataException();
        Directory.CreateDirectory(covers);
        using var input = new MemoryStream(Convert.FromBase64String(bytes));
        using var image = Image.FromStream(input, false, false);
        if ((long)image.Width * image.Height > 64000000) throw new InvalidDataException();
        double scale = Math.Min(1, 600.0 / Math.Max(image.Width, image.Height));
        using var thumb = new Bitmap(Math.Max(1,(int)(image.Width*scale)), Math.Max(1,(int)(image.Height*scale)));
        using (var g = Graphics.FromImage(thumb)) {
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.DrawImage(image, 0, 0, thumb.Width, thumb.Height);
        }
        thumb.Save(Path.Combine(covers,name), ImageFormat.Jpeg);
    }
    public void Serve(CoreWebView2Environment env, CoreWebView2WebResourceRequestedEventArgs e) {
        var req = e.Request;
        var uri = new Uri(req.Uri);
        var token = uri.AbsolutePath.TrimStart('/');
        string access = "Access-Control-Allow-Origin: " + PlayerWindow.Origin + "\r\n";
        e.Response = env.CreateWebResourceResponse(null,404,"Not Found","");
        if (uri.Scheme != "local-media" || (req.Method != "GET" && req.Method != "HEAD")) return;
        try {
            if (uri.Host == "cover" && coverName.IsMatch(token)) {
                string file = Path.Combine(covers,token);
                if (!File.Exists(file)) file = Path.Combine(oldCovers,token);
                if (!File.Exists(file)) return;
                e.Response = env.CreateWebResourceResponse(File.OpenRead(file),200,"OK",
                    access+"Content-Type: image/jpeg\r\nCache-Control: private, max-age=86400");
                return;
            }
            if (uri.Host != "audio" || !Files.TryGetValue(token, out string path)) return;
            if (!formats.TryGetValue(Path.GetExtension(path), out string type)) return;
            long size = new FileInfo(path).Length;
            string range = req.Headers.Contains("Range") ? req.Headers.GetHeader("Range") : "";
            if (!TryRange(size, range, out long start, out long end)) {
                e.Response = env.CreateWebResourceResponse(null,416,"Range Not Satisfiable",
                    access+"Content-Range: bytes */"+size+"\r\nContent-Length: 0");
                return;
            }
            long count = end - start + 1;
            string headers = access + "Accept-Ranges: bytes\r\nContent-Type: audio/"+type+
                "\r\nCache-Control: no-store\r\nContent-Length: "+count;
            if (range != "") headers += "\r\nContent-Range: bytes "+start+"-"+end+"/"+size;
            Stream body = req.Method=="HEAD" ? null : new Slice(path,start,count);
            e.Response = env.CreateWebResourceResponse(body, range==""?200:206, range==""?"OK":"Partial Content", headers);
        } catch (IOException) { } catch (UnauthorizedAccessException) { }
    }
    internal static bool TryRange(long size, string range, out long start, out long end) {
        start=0; end=size-1;
        if (range=="") return true;
        var m=Regex.Match(range, @"^bytes=([0-9]*)-([0-9]*)$",RegexOptions.IgnoreCase);
        if (!m.Success) return false;
        string first=m.Groups[1].Value, last=m.Groups[2].Value;
        if (first=="") {
            if (!long.TryParse(last, out long suffix)) return false;
            start=Math.Max(0,size-suffix);
        } else {
            if (!long.TryParse(first,out start)) return false;
            if (last!="") {
                if (!long.TryParse(last,out long n)) return false;
                end=Math.Min(n,end);
            }
        }
        return start<=end && start<size;
    }
    // WebView2 may seek within a response. Keep the stream coordinates relative to this byte range.
    sealed class Slice : Stream {
        readonly FileStream file;
        readonly long offset;
        public Slice(string path,long start,long count) {
            file = File.Open(path,FileMode.Open,FileAccess.Read,FileShare.ReadWrite|FileShare.Delete);
            offset=start; Length=count; Position=0;
        }
        public override long Length { get; }
        public override long Position {
            get => file.Position - offset;
            set { if (value < 0 || value > Length) throw new IOException(); file.Position=offset+value; }
        }
        public override int Read(byte[] data,int index,int count) =>
            file.Read(data,index,(int)Math.Min(count,Length-Position));
        public override long Seek(long n, SeekOrigin origin) =>
            Position=(origin==SeekOrigin.Begin?0:origin==SeekOrigin.Current?Position:Length)+n;
        public override bool CanRead => true;
        public override bool CanSeek => true;
        public override bool CanWrite => false;
        public override void Flush() {}
        public override void Write(byte[] data,int index,int count) => throw new NotSupportedException();
        public override void SetLength(long value) => throw new NotSupportedException();
        protected override void Dispose(bool disposing) { if (disposing) file.Dispose(); base.Dispose(disposing); }
    }
}
